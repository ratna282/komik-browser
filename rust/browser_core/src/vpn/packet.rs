const IPV4_HEADER_LEN: usize = 20;
const UDP_HEADER_LEN: usize = 8;
const MAX_UDP_PAYLOAD: usize = u16::MAX as usize - IPV4_HEADER_LEN - UDP_HEADER_LEN;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DnsDatagram {
    pub src_ip: [u8; 4],
    pub src_port: u16,
    pub dst_ip: [u8; 4],
    pub dst_port: u16,
    pub payload: Vec<u8>,
}

pub fn parse_ipv4_udp_dns_query(packet: &[u8]) -> Option<DnsDatagram> {
    if packet.len() < IPV4_HEADER_LEN {
        return None;
    }
    let version = packet[0] >> 4;
    let ihl = ((packet[0] & 0x0f) as usize) * 4;
    if version != 4 || ihl < IPV4_HEADER_LEN || ihl > packet.len() {
        return None;
    }
    let total_len = u16::from_be_bytes([packet[2], packet[3]]) as usize;
    if total_len < ihl + UDP_HEADER_LEN || total_len > packet.len() {
        return None;
    }
    if packet[9] != 17 {
        return None;
    }
    let flags_fragment = u16::from_be_bytes([packet[6], packet[7]]);
    if flags_fragment & 0x3fff != 0 {
        return None;
    }
    let src_ip = [packet[12], packet[13], packet[14], packet[15]];
    let dst_ip = [packet[16], packet[17], packet[18], packet[19]];
    let src_port = u16::from_be_bytes([packet[ihl], packet[ihl + 1]]);
    let dst_port = u16::from_be_bytes([packet[ihl + 2], packet[ihl + 3]]);
    let udp_len = u16::from_be_bytes([packet[ihl + 4], packet[ihl + 5]]) as usize;
    if udp_len < UDP_HEADER_LEN || ihl + udp_len > total_len {
        return None;
    }
    if dst_port != 53 && src_port != 53 {
        return None;
    }
    let payload_start = ihl + UDP_HEADER_LEN;
    let payload_end = ihl + udp_len;
    if payload_end <= payload_start {
        return None;
    }
    Some(DnsDatagram {
        src_ip,
        src_port,
        dst_ip,
        dst_port,
        payload: packet[payload_start..payload_end].to_vec(),
    })
}

pub fn build_ipv4_udp_reply(
    src_ip: [u8; 4],
    src_port: u16,
    dst_ip: [u8; 4],
    dst_port: u16,
    payload: &[u8],
) -> Vec<u8> {
    let payload = &payload[..payload.len().min(MAX_UDP_PAYLOAD)];
    let udp_len = UDP_HEADER_LEN + payload.len();
    let total_len = IPV4_HEADER_LEN + udp_len;
    let mut packet = vec![0u8; total_len];

    packet[0] = 0x45;
    packet[1] = 0;
    packet[2..4].copy_from_slice(&(total_len as u16).to_be_bytes());
    packet[4..6].copy_from_slice(&[0, 0]);
    packet[6..8].copy_from_slice(&0x4000u16.to_be_bytes());
    packet[8] = 64;
    packet[9] = 17;
    packet[12..16].copy_from_slice(&src_ip);
    packet[16..20].copy_from_slice(&dst_ip);
    let header_checksum = checksum(&packet[..IPV4_HEADER_LEN]);
    packet[10..12].copy_from_slice(&header_checksum.to_be_bytes());

    let udp = IPV4_HEADER_LEN;
    packet[udp..udp + 2].copy_from_slice(&src_port.to_be_bytes());
    packet[udp + 2..udp + 4].copy_from_slice(&dst_port.to_be_bytes());
    packet[udp + 4..udp + 6].copy_from_slice(&(udp_len as u16).to_be_bytes());
    packet[udp + 8..].copy_from_slice(payload);

    let mut pseudo = Vec::with_capacity(12 + udp_len);
    pseudo.extend_from_slice(&src_ip);
    pseudo.extend_from_slice(&dst_ip);
    pseudo.push(0);
    pseudo.push(17);
    pseudo.extend_from_slice(&(udp_len as u16).to_be_bytes());
    pseudo.extend_from_slice(&packet[udp..]);
    let mut udp_checksum = checksum(&pseudo);
    if udp_checksum == 0 {
        udp_checksum = 0xffff;
    }
    packet[udp + 6..udp + 8].copy_from_slice(&udp_checksum.to_be_bytes());
    packet
}

fn checksum(data: &[u8]) -> u16 {
    let mut sum: u32 = 0;
    let mut chunks = data.chunks_exact(2);
    for chunk in &mut chunks {
        sum += u16::from_be_bytes([chunk[0], chunk[1]]) as u32;
    }
    if let Some(&last) = chunks.remainder().first() {
        sum += (last as u32) << 8;
    }
    while (sum >> 16) != 0 {
        sum = (sum & 0xffff) + (sum >> 16);
    }
    !(sum as u16)
}
