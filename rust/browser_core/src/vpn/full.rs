use super::config::{VpnConfig, VpnError};
use super::OwnedFd;
use tokio_util::sync::CancellationToken;

#[cfg(unix)]
mod platform {
    use super::super::dns_only::answer_dns_query;
    use super::super::packet::{
        build_ipv4_udp_reply, parse_ipv4_udp_dns_query,
    };
    use super::super::target::is_tunnelable;
    use super::super::{VpnConfig, VpnError};
    use crate::proxy::{self, ProxyConfig};
    use smoltcp::iface::{Config, Interface, SocketHandle, SocketSet};
    use smoltcp::phy::{
        ChecksumCapabilities, Device, DeviceCapabilities, Medium, RxToken, TxToken,
    };
    use smoltcp::socket::tcp::{self, State};
    use smoltcp::socket::Socket;
    use smoltcp::time::Instant as SmolInstant;
    use smoltcp::wire::{
        HardwareAddress, IpAddress, IpCidr, IpListenEndpoint, IpProtocol, Ipv4Address,
        Ipv4Packet, TcpPacket,
    };
    use std::collections::{HashMap, HashSet, VecDeque};
    use std::io;
    use std::net::IpAddr;
    use std::os::fd::{AsRawFd, OwnedFd};
    use std::sync::Arc;
    use std::time::Duration;
    use tokio::io::unix::AsyncFd;
    use tokio::io::{AsyncReadExt, AsyncWriteExt, Interest};
    use tokio::sync::mpsc;
    use tokio_util::sync::CancellationToken;

    const TUN_LOCAL_IP: [u8; 4] = [10, 111, 222, 1];
    const TUN_MTU: usize = 1500;
    const TCP_BUFFER_SIZE: usize = 32 * 1024;
    const POLL_INTERVAL: Duration = Duration::from_millis(20);
    const PROXY_CONNECT_TIMEOUT: Duration = Duration::from_secs(10);

    pub async fn run(
        fd: OwnedFd,
        config: VpnConfig,
        cancel: CancellationToken,
    ) -> Result<(), VpnError> {
        let proxy_config = config
            .proxy
            .clone()
            .ok_or_else(|| VpnError::InvalidConfig("Mode full membutuhkan proxy".to_string()))?;
        set_nonblocking(&fd)?;
        let async_fd = Arc::new(
            unsafe { AsyncFd::register_with_interest(fd, Interest::READABLE | Interest::WRITABLE) }
                .map_err(|e| VpnError::Io(e.to_string()))?,
        );

        let mut device = TunDevice::new(Arc::clone(&async_fd));
        let mut iface_config = Config::new(HardwareAddress::Ip);
        iface_config.random_seed = random_seed();
        let mut iface = Interface::new(iface_config, &mut device, SmolInstant::now());
        iface.update_ip_addrs(|addrs| {
            let _ = addrs.push(IpCidr::new(IpAddress::v4(
                TUN_LOCAL_IP[0],
                TUN_LOCAL_IP[1],
                TUN_LOCAL_IP[2],
                TUN_LOCAL_IP[3],
            ), 32));
        });
        iface.set_any_ip(true);
        let gateway = Ipv4Address::new(
            TUN_LOCAL_IP[0],
            TUN_LOCAL_IP[1],
            TUN_LOCAL_IP[2],
            TUN_LOCAL_IP[3],
        );
        iface
            .routes_mut()
            .add_default_ipv4_route(gateway)
            .map_err(|e| VpnError::Io(format!("Gagal menambah rute default: {e}")))?;

        let mut sockets = SocketSet::new(Vec::new());
        let mut listeners: HashMap<u16, Vec<SocketHandle>> = HashMap::new();
        let mut flows: HashMap<SocketHandle, Flow> = HashMap::new();
        let (event_tx, mut event_rx) = mpsc::channel::<FlowEvent>(256);
        let doh_client = reqwest::Client::builder()
            .timeout(Duration::from_secs(8))
            .build()
            .map_err(|e| VpnError::Io(e.to_string()))?;
        let doh_url = config.doh_url.clone();
        let mut next_flow_id: u64 = 1;
        let mut read_buf = vec![0u8; 32767];
        let mut tick = tokio::time::interval(POLL_INTERVAL);
        tick.set_missed_tick_behavior(tokio::time::MissedTickBehavior::Skip);

        loop {
            enum Wake {
                Cancel,
                Readable,
                Event(Option<FlowEvent>),
                Tick,
            }

            let wake = tokio::select! {
                _ = cancel.cancelled() => Wake::Cancel,
                ready = async_fd.readable() => {
                    let guard = ready.map_err(|e| VpnError::Io(e.to_string()))?;
                    drop(guard);
                    Wake::Readable
                }
                event = event_rx.recv() => Wake::Event(event),
                _ = tick.tick() => Wake::Tick,
            };

            match wake {
                Wake::Cancel => break,
                Wake::Readable => loop {
                    let read = match async_fd.try_io(Interest::READABLE, |inner| {
                        read_fd(inner, &mut read_buf)
                    }) {
                        Ok(n) => n,
                        Err(e) if e.kind() == io::ErrorKind::WouldBlock => break,
                        Err(e) if e.kind() == io::ErrorKind::Interrupted => continue,
                        Err(e) => return Err(VpnError::Io(e.to_string())),
                    };
                    if read == 0 {
                        break;
                    }
                    let packet = read_buf[..read].to_vec();
                    handle_incoming_packet(
                        &packet,
                        &mut device,
                        &mut sockets,
                        &mut listeners,
                        &async_fd,
                        &doh_client,
                        &doh_url,
                        &cancel,
                    );
                    drive(
                        &mut iface,
                        &mut device,
                        &mut sockets,
                        &mut listeners,
                        &mut flows,
                        &proxy_config,
                        &event_tx,
                        &cancel,
                        &mut next_flow_id,
                    );
                },
                Wake::Event(Some(event)) => {
                    apply_event(event, &mut flows, &mut sockets);
                    drive(
                        &mut iface,
                        &mut device,
                        &mut sockets,
                        &mut listeners,
                        &mut flows,
                        &proxy_config,
                        &event_tx,
                        &cancel,
                        &mut next_flow_id,
                    );
                }
                Wake::Event(None) => break,
                Wake::Tick => drive(
                    &mut iface,
                    &mut device,
                    &mut sockets,
                    &mut listeners,
                    &mut flows,
                    &proxy_config,
                    &event_tx,
                    &cancel,
                    &mut next_flow_id,
                ),
            }
        }
        Ok(())
    }

    struct TunDevice {
        fd: Arc<AsyncFd<OwnedFd>>,
        rx_queue: VecDeque<Vec<u8>>,
    }

    impl TunDevice {
        fn new(fd: Arc<AsyncFd<OwnedFd>>) -> Self {
            Self {
                fd,
                rx_queue: VecDeque::new(),
            }
        }

        fn push(&mut self, packet: Vec<u8>) {
            if self.rx_queue.len() >= 256 {
                self.rx_queue.pop_front();
            }
            self.rx_queue.push_back(packet);
        }
    }

    struct TunRxToken {
        packet: Vec<u8>,
    }

    struct TunTxToken {
        fd: Arc<AsyncFd<OwnedFd>>,
    }

    impl Device for TunDevice {
        type RxToken<'a> = TunRxToken where Self: 'a;
        type TxToken<'a> = TunTxToken where Self: 'a;

        fn receive(
            &mut self,
            _timestamp: SmolInstant,
        ) -> Option<(Self::RxToken<'_>, Self::TxToken<'_>)> {
            let packet = self.rx_queue.pop_front()?;
            Some((
                TunRxToken { packet },
                TunTxToken {
                    fd: Arc::clone(&self.fd),
                },
            ))
        }

        fn transmit(&mut self, _timestamp: SmolInstant) -> Option<Self::TxToken<'_>> {
            Some(TunTxToken {
                fd: Arc::clone(&self.fd),
            })
        }

        fn capabilities(&self) -> DeviceCapabilities {
            let mut caps = DeviceCapabilities::default();
            caps.medium = Medium::Ip;
            caps.max_transmission_unit = TUN_MTU;
            caps.checksum = ChecksumCapabilities::default();
            caps
        }
    }

    impl RxToken for TunRxToken {
        fn consume<R, F>(mut self, f: F) -> R
        where
            F: FnOnce(&mut [u8]) -> R,
        {
            f(&mut self.packet)
        }
    }

    impl TxToken for TunTxToken {
        fn consume<R, F>(self, len: usize, f: F) -> R
        where
            F: FnOnce(&mut [u8]) -> R,
        {
            let mut packet = vec![0u8; len];
            let result = f(&mut packet);
            let _ = self.fd.try_io(Interest::WRITABLE, |inner| {
                write_fd(inner, &packet).map(|_| ())
            });
            result
        }
    }

    struct Flow {
        id: u64,
        local_tx: Option<mpsc::UnboundedSender<Vec<u8>>>,
        pending_tx: VecDeque<u8>,
        remote_closed: bool,
        close_requested: bool,
    }

    enum FlowEvent {
        RemoteData(u64, Vec<u8>),
        RemoteClosed(u64),
        Failed(u64),
    }

    #[allow(clippy::too_many_arguments)]
    fn handle_incoming_packet(
        packet: &[u8],
        device: &mut TunDevice,
        sockets: &mut SocketSet<'static>,
        listeners: &mut HashMap<u16, Vec<SocketHandle>>,
        async_fd: &Arc<AsyncFd<OwnedFd>>,
        doh_client: &reqwest::Client,
        doh_url: &str,
        cancel: &CancellationToken,
    ) {
        if packet.is_empty() || (packet[0] >> 4) != 4 {
            return;
        }
        let Ok(ipv4) = Ipv4Packet::new_checked(packet) else {
            return;
        };
        let dst_ip = ipv4.dst_addr();
        let dst_addr = IpAddr::V4(std::net::Ipv4Addr::from(dst_ip.0));
        let protocol = ipv4.next_header();
        match protocol {
            IpProtocol::Udp => {
                let Some(datagram) = parse_ipv4_udp_dns_query(packet) else {
                    return;
                };
                if datagram.dst_port != 53
                    || !is_tunnelable(IpAddr::V4(std::net::Ipv4Addr::from(datagram.dst_ip)))
                {
                    return;
                }
                let fd = Arc::clone(async_fd);
                let client = doh_client.clone();
                let url = doh_url.to_string();
                let task_cancel = cancel.clone();
                tokio::spawn(async move {
                    let answer = tokio::select! {
                        _ = task_cancel.cancelled() => return,
                        answer = answer_dns_query(&client, &url, &datagram.payload) => answer,
                    };
                    let reply = build_ipv4_udp_reply(
                        datagram.dst_ip,
                        datagram.dst_port,
                        datagram.src_ip,
                        datagram.src_port,
                        &answer,
                    );
                    let _ = tokio::select! {
                        _ = task_cancel.cancelled() => Ok(()),
                        result = write_packet(&fd, &reply) => result,
                    };
                });
            }
            IpProtocol::Tcp => {
                if !is_tunnelable(dst_addr) {
                    return;
                }
                let Ok(tcp) = TcpPacket::new_checked(ipv4.payload()) else {
                    return;
                };
                if tcp.syn() && !tcp.ack() {
                    ensure_listener(tcp.dst_port(), sockets, listeners);
                }
                device.push(packet.to_vec());
            }
            _ => {}
        }
    }

    fn ensure_listener(
        port: u16,
        sockets: &mut SocketSet<'static>,
        listeners: &mut HashMap<u16, Vec<SocketHandle>>,
    ) {
        prune_listeners(sockets, listeners);
        let port_listeners = listeners.entry(port).or_default();
        if !port_listeners.is_empty() {
            return;
        }
        let rx = tcp::SocketBuffer::new(vec![0u8; TCP_BUFFER_SIZE]);
        let tx = tcp::SocketBuffer::new(vec![0u8; TCP_BUFFER_SIZE]);
        let mut socket = tcp::Socket::new(rx, tx);
        let endpoint = IpListenEndpoint {
            addr: None,
            port,
        };
        if socket.listen(endpoint).is_ok() {
            let handle = sockets.add(socket);
            port_listeners.push(handle);
        }
    }

    fn prune_listeners(
        sockets: &mut SocketSet<'static>,
        listeners: &mut HashMap<u16, Vec<SocketHandle>>,
    ) {
        listeners.retain(|_, handles| {
            handles.retain(|handle| {
                sockets
                    .get::<tcp::Socket>(*handle)
                    .state()
                    == State::Listen
            });
            !handles.is_empty()
        });
    }

    fn apply_event(
        event: FlowEvent,
        flows: &mut HashMap<SocketHandle, Flow>,
        sockets: &mut SocketSet<'static>,
    ) {
        match event {
            FlowEvent::RemoteData(flow_id, data) => {
                if let Some(flow) = flows.values_mut().find(|flow| flow.id == flow_id) {
                    flow.pending_tx.extend(data);
                }
            }
            FlowEvent::RemoteClosed(flow_id) => {
                if let Some(flow) = flows.values_mut().find(|flow| flow.id == flow_id) {
                    flow.remote_closed = true;
                }
            }
            FlowEvent::Failed(flow_id) => {
                let handle = flows
                    .iter()
                    .find(|(_, flow)| flow.id == flow_id)
                    .map(|(handle, _)| *handle);
                if let Some(handle) = handle {
                    if let Some(flow) = flows.get_mut(&handle) {
                        flow.local_tx = None;
                    }
                    sockets.get_mut::<tcp::Socket>(handle).abort();
                }
            }
        }
    }

    #[allow(clippy::too_many_arguments)]
    fn drive(
        iface: &mut Interface,
        device: &mut TunDevice,
        sockets: &mut SocketSet<'static>,
        listeners: &mut HashMap<u16, Vec<SocketHandle>>,
        flows: &mut HashMap<SocketHandle, Flow>,
        proxy_config: &ProxyConfig,
        event_tx: &mpsc::Sender<FlowEvent>,
        cancel: &CancellationToken,
        next_flow_id: &mut u64,
    ) {
        iface.poll(SmolInstant::now(), device, sockets);

        let mut remove_handles: Vec<SocketHandle> = Vec::new();
        let mut new_flows: Vec<(u64, IpEndpointInfo)> = Vec::new();

        {
            let mut to_remove_set: HashSet<SocketHandle> = HashSet::new();
            for (handle, socket_any) in sockets.iter_mut() {
                let Socket::Tcp(socket) = socket_any else {
                    continue;
                };
                let state = socket.state();
                if state == State::Closed {
                    to_remove_set.insert(handle);
                    continue;
                }
                if state == State::Listen
                    || state == State::SynReceived
                    || state == State::SynSent
                {
                    continue;
                }
                if !flows.contains_key(&handle) {
                    if state != State::Established {
                        if state == State::TimeWait {
                            to_remove_set.insert(handle);
                        }
                        continue;
                    }
                    let Some(remote) = socket.remote_endpoint() else {
                        socket.abort();
                        continue;
                    };
                    let IpAddress::Ipv4(remote_v4) = remote.addr;
                    if !is_tunnelable(IpAddr::V4(std::net::Ipv4Addr::from(remote_v4.0))) {
                        socket.abort();
                        continue;
                    }
                    let flow_id = *next_flow_id;
                    *next_flow_id = next_flow_id.wrapping_add(1);
                    let (local_tx, local_rx) = mpsc::unbounded_channel::<Vec<u8>>();
                    flows.insert(
                        handle,
                        Flow {
                            id: flow_id,
                            local_tx: Some(local_tx),
                            pending_tx: VecDeque::new(),
                            remote_closed: false,
                            close_requested: false,
                        },
                    );
                    new_flows.push((
                        flow_id,
                        IpEndpointInfo {
                            host: remote_v4.to_string(),
                            port: remote.port,
                            local_rx,
                        },
                    ));
                    continue;
                }

                let flow = flows.get_mut(&handle).expect("flow baru saja diperiksa");
                drain_receive_buffer(socket, flow);
                if state == State::CloseWait {
                    flow.local_tx = None;
                }
                drain_pending_send(socket, flow);
                if flow.remote_closed
                    && flow.pending_tx.is_empty()
                    && !flow.close_requested
                    && socket.may_send()
                {
                    socket.close();
                    flow.close_requested = true;
                }
                if socket.state() == State::Closed || socket.state() == State::TimeWait {
                    to_remove_set.insert(handle);
                }
            }
            remove_handles.extend(to_remove_set);
        }

        for (flow_id, target) in new_flows {
            let proxy = proxy_config.clone();
            let event_tx = event_tx.clone();
            let cancel = cancel.clone();
            tokio::spawn(async move {
                relay_flow(
                    flow_id,
                    proxy,
                    target.host,
                    target.port,
                    target.local_rx,
                    event_tx,
                    cancel,
                )
                .await;
            });
        }

        for handle in remove_handles {
            flows.remove(&handle);
            prune_listeners(sockets, listeners);
            let _ = sockets.remove(handle);
        }
        prune_listeners(sockets, listeners);
    }

    struct IpEndpointInfo {
        host: String,
        port: u16,
        local_rx: mpsc::UnboundedReceiver<Vec<u8>>,
    }

    fn drain_receive_buffer(socket: &mut tcp::Socket<'_>, flow: &mut Flow) {
        if flow.local_tx.is_none() {
            return;
        }
        let mut buf = [0u8; 8192];
        while socket.can_recv() {
            match socket.recv_slice(&mut buf) {
                Ok(0) => break,
                Ok(n) => {
                    let Some(tx) = flow.local_tx.as_ref() else {
                        break;
                    };
                    if tx.send(buf[..n].to_vec()).is_err() {
                        flow.local_tx = None;
                        break;
                    }
                }
                Err(_) => break,
            }
        }
    }

    fn drain_pending_send(socket: &mut tcp::Socket<'_>, flow: &mut Flow) {
        while socket.can_send() && !flow.pending_tx.is_empty() {
            let chunk = flow.pending_tx.make_contiguous();
            match socket.send_slice(chunk) {
                Ok(0) => break,
                Ok(n) => {
                    flow.pending_tx.drain(..n);
                }
                Err(_) => break,
            }
        }
    }

    async fn relay_flow(
        flow_id: u64,
        proxy: ProxyConfig,
        host: String,
        port: u16,
        mut local_rx: mpsc::UnboundedReceiver<Vec<u8>>,
        event_tx: mpsc::Sender<FlowEvent>,
        cancel: CancellationToken,
    ) {
        let stream = tokio::select! {
            _ = cancel.cancelled() => return,
            result = proxy::connect_via(&proxy, &host, port, PROXY_CONNECT_TIMEOUT) => result,
        };
        let stream = match stream {
            Ok(stream) => stream,
            Err(_) => {
                let _ = event_tx.send(FlowEvent::Failed(flow_id)).await;
                return;
            }
        };
        let (mut reader, mut writer) = stream.into_split();
        let mut local_open = true;
        let mut buf = vec![0u8; 16 * 1024];
        loop {
            tokio::select! {
                _ = cancel.cancelled() => break,
                local = local_rx.recv(), if local_open => {
                    match local {
                        Some(chunk) => {
                            if writer.write_all(&chunk).await.is_err() {
                                let _ = event_tx.send(FlowEvent::Failed(flow_id)).await;
                                break;
                            }
                        }
                        None => {
                            local_open = false;
                            let _ = writer.shutdown().await;
                        }
                    }
                }
                remote = reader.read(&mut buf) => {
                    match remote {
                        Ok(0) => {
                            let _ = event_tx.send(FlowEvent::RemoteClosed(flow_id)).await;
                            break;
                        }
                        Ok(n) => {
                            if event_tx
                                .send(FlowEvent::RemoteData(flow_id, buf[..n].to_vec()))
                                .await
                                .is_err()
                            {
                                break;
                            }
                        }
                        Err(_) => {
                            let _ = event_tx.send(FlowEvent::Failed(flow_id)).await;
                            break;
                        }
                    }
                }
            }
        }
    }

    fn read_fd(fd: &OwnedFd, buf: &mut [u8]) -> io::Result<usize> {
        let n = unsafe { libc::read(fd.as_raw_fd(), buf.as_mut_ptr().cast(), buf.len()) };
        if n < 0 {
            Err(io::Error::last_os_error())
        } else {
            Ok(n as usize)
        }
    }

    fn write_fd(fd: &OwnedFd, data: &[u8]) -> io::Result<usize> {
        let n = unsafe { libc::write(fd.as_raw_fd(), data.as_ptr().cast(), data.len()) };
        if n < 0 {
            Err(io::Error::last_os_error())
        } else {
            Ok(n as usize)
        }
    }

    async fn write_packet(fd: &AsyncFd<OwnedFd>, data: &[u8]) -> io::Result<()> {
        let mut offset = 0;
        while offset < data.len() {
            let mut guard = fd.writable().await?;
            match guard.try_io(|inner| {
                write_fd(inner.get_ref(), &data[offset..])
            }) {
                Ok(Ok(0)) => {
                    return Err(io::Error::new(
                        io::ErrorKind::WriteZero,
                        "tulis TUN mengembalikan 0",
                    ))
                }
                Ok(Ok(n)) => offset += n,
                Ok(Err(e)) => return Err(e),
                Err(_would_block) => continue,
            }
        }
        Ok(())
    }

    fn set_nonblocking(fd: &OwnedFd) -> Result<(), VpnError> {
        let raw = fd.as_raw_fd();
        let flags = unsafe { libc::fcntl(raw, libc::F_GETFL) };
        if flags < 0 {
            return Err(VpnError::Io(io::Error::last_os_error().to_string()));
        }
        if unsafe { libc::fcntl(raw, libc::F_SETFL, flags | libc::O_NONBLOCK) } < 0 {
            return Err(VpnError::Io(io::Error::last_os_error().to_string()));
        }
        Ok(())
    }

    fn random_seed() -> u64 {
        use std::time::{SystemTime, UNIX_EPOCH};
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|duration| duration.as_nanos() as u64)
            .unwrap_or(0x9e37_79b9_7f4a_7c15);
        nanos ^ (std::process::id() as u64).rotate_left(32)
    }
}

pub async fn run_full_tunnel(
    fd: OwnedFd,
    config: VpnConfig,
    cancel: CancellationToken,
) -> Result<(), VpnError> {
    #[cfg(unix)]
    {
        platform::run(fd, config, cancel).await
    }
    #[cfg(not(unix))]
    {
        let _ = (fd, config, cancel);
        Err(VpnError::Unsupported)
    }
}
