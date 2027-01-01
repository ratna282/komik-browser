package com.rafiramadhan.komikbrowser.translator

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class ScannedTextBlock(val id: Int, val text: String)

data class ScanStats(
    val scanned: Int = 0,
    val alreadyDone: Int = 0,
    val hidden: Int = 0,
    val nonText: Int = 0,
    val tooShort: Int = 0,
    val excludedTag: Int = 0,
    val excludedChrome: Int = 0,
    val dirty: Int = 0,
    val replaced: Int = 0,
    val appliedTotal: Int = 0,
    val limitReached: Int = 0,
    val skipped: Map<String, Int> = emptyMap(),
)

data class TextScanResult(
    val newBlocks: List<ScannedTextBlock>,
    val stats: ScanStats,
    val more: Boolean,
    val href: String = "",
    val token: String? = null,
)

data class TextRescanProbe(
    val dirty: Boolean,
    val href: String,
    val token: String?,
    val valid: Boolean,
)

object PageScripts {
    fun collectTextScript(
        reset: Boolean = true,
        includeAttrs: Boolean = false,
        includeTitle: Boolean = false,
    ): String = """
        (function() {
          try {
            var doReset = $reset;
            var includeAttrs = $includeAttrs;
            var includeTitle = $includeTitle;
            if (doReset) {
              var saved = window.__kbTrOriginal || {};
              var marked = document.querySelectorAll('[data-kb-tr]');
              for (var m = 0; m < marked.length; m++) {
                var old = marked[m];
                if (old.__kbTrWrapped && old.parentNode) {
                  old.parentNode.replaceChild(document.createTextNode(old.__kbTrOriginalText || ''), old);
                } else {
                  var oid = old.getAttribute('data-kb-tr');
                  if (oid !== null && Object.prototype.hasOwnProperty.call(saved, oid)) {
                    old.innerHTML = saved[oid];
                  }
                  old.removeAttribute('data-kb-tr');
                }
              }
              var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
              for (var a = 0; a < attrEls.length; a++) {
                var ae = attrEls[a];
                var amap = (ae.__kbTrAttrMap || {});
                Object.keys(amap).forEach(function(name) {
                  try { ae.setAttribute(name, amap[name].orig); } catch (err) {}
                });
                ae.removeAttribute('data-kb-tr-attr');
                try { delete ae.__kbTrAttrMap; } catch (err2) { ae.__kbTrAttrMap = null; }
              }
              if (window.__kbTrTitleId !== undefined && window.__kbTrTitleOriginal !== undefined) {
                try { document.title = window.__kbTrTitleOriginal; } catch (err3) {}
              }
              window.__kbTrTitleId = undefined;
              window.__kbTrOriginal = {};
              window.__kbTrDedupe = {};
              window.__kbTrNextId = 0;
            }
            if (!window.__kbTrOriginal) window.__kbTrOriginal = {};
            if (!window.__kbTrDedupe) window.__kbTrDedupe = {};
            if (typeof window.__kbTrNextId !== 'number') window.__kbTrNextId = 0;
            var skipTags = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, PRE: 1, CODE: 1 };
            var selector = 'h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,th,dt,dd,a,button,label,summary,legend';
            void selector;
            function visible(el) {
              if (!el || !el.getClientRects) return false;
              var rects = el.getClientRects();
              if (!rects || rects.length === 0) return false;
              var style = window.getComputedStyle ? window.getComputedStyle(el) : null;
              if (style && (style.display === 'none' || style.visibility === 'hidden')) return false;
              return true;
            }
            function skipped(el) {
              var p = el;
              while (p) {
                if (p.tagName && skipTags[p.tagName]) return true;
                if (p.id === 'kb-tr-overlay-root' || p.id === 'kb-reader') return true;
                if (p.getAttribute && p.getAttribute('data-kb-tr')) return true;
                if (p.host) { p = p.host; continue; }
                if (p === document.body) break;
                p = p.parentElement;
              }
              return false;
            }
            function isTranslatable(text) {
              var t = (text || '').replace(/\s+/g, ' ').trim();
              if (t.length < 2) return false;
              if (!/[A-Za-z\u00C0-\u02AF\u0370-\u1FFF\u3040-\u9FFF\uAC00-\uD7AF]/.test(t)) return false;
              if (/^[0-9]+([.,:\/\-\s][0-9]+)*[%\s]*$/.test(t)) return false;
              if (/^(https?:\/\/|www\.)\S+/i.test(t)) return false;
              if (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(t)) return false;
              return true;
            }
            var budgets = { count: 0, chars: 0, maxCount: 80, maxChars: 8000 };
            var texts = [];
            function assignId(normalized) {
              if (Object.prototype.hasOwnProperty.call(window.__kbTrDedupe, normalized)) {
                return { id: window.__kbTrDedupe[normalized], fresh: false };
              }
              if (budgets.count >= budgets.maxCount || budgets.chars + normalized.length > budgets.maxChars) {
                return null;
              }
              var id = String(window.__kbTrNextId);
              window.__kbTrNextId = window.__kbTrNextId + 1;
              window.__kbTrDedupe[normalized] = id;
              budgets.count = budgets.count + 1;
              budgets.chars = budgets.chars + normalized.length;
              texts.push(normalized);
              return { id: id, fresh: true };
            }
            function wrapTextNode(node) {
              var parent = node.parentNode;
              if (!parent) return;
              var el = node.parentElement;
              if (!el || skipped(el) || !visible(el)) return;
              var normalized = (node.nodeValue || '').replace(/\s+/g, ' ').trim();
              if (!isTranslatable(normalized)) return;
              if (parent.tagName === 'TITLE') return;
              var assigned = assignId(normalized);
              if (!assigned) return;
              var span = document.createElement('span');
              span.setAttribute('data-kb-tr', assigned.id);
              span.__kbTrWrapped = true;
              span.__kbTrOriginalText = node.nodeValue || '';
              span.textContent = node.nodeValue || '';
              parent.replaceChild(span, node);
            }
            var visitedRoots = [];
            function walk(root) {
              if (!root) return;
              for (var r = 0; r < visitedRoots.length; r++) { if (visitedRoots[r] === root) return; }
              visitedRoots.push(root);
              var nodes = root.childNodes || [];
              for (var i = 0; i < nodes.length; i++) {
                var node = nodes[i];
                if (node.nodeType === 3) {
                  wrapTextNode(node);
                } else if (node.nodeType === 1) {
                  var tag = node.tagName;
                  if (tag === 'IFRAME') {
                    try {
                      if (node.contentDocument) walk(node.contentDocument);
                    } catch (e) {}
                    continue;
                  }
                  if (skipTags[tag]) continue;
                  if (node.id === 'kb-tr-overlay-root' || node.id === 'kb-reader') continue;
                  if (node.shadowRoot) walk(node.shadowRoot);
                  walk(node);
                }
              }
            }
            walk(document);

            if (includeAttrs === true) {
              var attrNames = ['placeholder', 'title', 'alt', 'aria-label'];
              var els = document.querySelectorAll('input,textarea,img,[placeholder],[title],[alt],[aria-label]');
              for (var ei = 0; ei < els.length; ei++) {
                var e = els[ei];
                if (e.id === 'kb-tr-overlay-root' || e.id === 'kb-reader') continue;
                if (e.hasAttribute('data-kb-tr')) continue;
                if (!visible(e)) continue;
                var names = attrNames.slice();
                if (e.tagName === 'INPUT' && (e.type === 'button' || e.type === 'submit' || e.type === 'reset' || e.type === 'text' || e.type === 'search')) {
                  names.push('value');
                }
                for (var ni = 0; ni < names.length; ni++) {
                  var attr = names[ni];
                  if (!e.hasAttribute(attr)) continue;
                  var value = e.getAttribute(attr) || '';
                  var norm = value.replace(/\s+/g, ' ').trim();
                  if (!isTranslatable(norm)) continue;
                  var aAssigned = assignId(norm);
                  if (!aAssigned) continue;
                  e.setAttribute('data-kb-tr-attr', '1');
                  if (!e.__kbTrAttrMap) e.__kbTrAttrMap = {};
                  e.__kbTrAttrMap[attr] = { id: aAssigned.id, orig: value };
                }
              }
            }

            if (includeTitle === true && window.__kbTrTitleId === undefined && document.title) {
              var titleNorm = document.title.replace(/\s+/g, ' ').trim();
              if (isTranslatable(titleNorm)) {
                var tAssigned = assignId(titleNorm);
                if (tAssigned) {
                  window.__kbTrTitleId = tAssigned.id;
                  window.__kbTrTitleOriginal = document.title;
                }
              }
            }
            return JSON.stringify(texts);
          } catch (e) {
            return JSON.stringify([]);
          }
        })()
    """.trimIndent()

    fun applyTranslationsScript(translations: List<String?>): String {
        val array = JSONArray()
        translations.forEach { value ->
            if (value == null) array.put(org.json.JSONObject.NULL) else array.put(value)
        }
        return """
            (function() {
              try {
                var translations = $array;
                window.__kbTrApplying = true;
                if (!window.__kbTrApplied) window.__kbTrApplied = {};
                if (!window.__kbTrAutoRetryCount) window.__kbTrAutoRetryCount = {};
                var els = document.querySelectorAll('[data-kb-tr]');
                for (var i = 0; i < els.length; i++) {
                  var el = els[i];
                  var id = parseInt(el.getAttribute('data-kb-tr'), 10);
                  if (!isNaN(id) && id >= 0 && id < translations.length) {
                    var text = translations[id];
                    if (typeof text === 'string' && text.length > 0) {
                      el.textContent = text;
                      el.setAttribute('data-kb-tr-state', 'done');
                      window.__kbTrApplied[String(id)] = text;
                    }
                  }
                }
                var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
                for (var a = 0; a < attrEls.length; a++) {
                  var ae = attrEls[a];
                  var amap = (ae.__kbTrAttrMap || {});
                  Object.keys(amap).forEach(function(attrName) {
                    var aeId = parseInt(amap[attrName].id, 10);
                    if (!isNaN(aeId) && aeId >= 0 && aeId < translations.length) {
                      var attrText = translations[aeId];
                      if (typeof attrText === 'string' && attrText.length > 0) {
                        try { ae.setAttribute(attrName, attrText); } catch (err) {}
                        window.__kbTrApplied[String(aeId)] = attrText;
                        ae.setAttribute('data-kb-tr-state', 'done');
                      }
                    }
                  });
                }
                if (window.__kbTrTitleId !== undefined) {
                  var tid = parseInt(window.__kbTrTitleId, 10);
                  if (!isNaN(tid) && tid >= 0 && tid < translations.length) {
                    var tText = translations[tid];
                    if (typeof tText === 'string' && tText.length > 0) {
                      document.title = tText;
                      window.__kbTrApplied[String(tid)] = tText;
                    }
                  }
                }
                window.__kbTrApplying = false;
                return true;
              } catch (e) {
                window.__kbTrApplying = false;
                return false;
              }
            })()
        """.trimIndent()
    }

    fun restoreTextScript(): String = """
        (function() {
          try {
            var saved = window.__kbTrOriginal || {};
            var els = document.querySelectorAll('[data-kb-tr]');
            for (var i = 0; i < els.length; i++) {
              var el = els[i];
              if (el.__kbTrWrapped && el.parentNode) {
                el.parentNode.replaceChild(document.createTextNode(el.__kbTrOriginalText || ''), el);
                continue;
              }
              var id = el.getAttribute('data-kb-tr');
              if (id !== null && Object.prototype.hasOwnProperty.call(saved, id)) {
                el.innerHTML = saved[id];
              }
              el.removeAttribute('data-kb-tr');
            }
            var attrEls = document.querySelectorAll('[data-kb-tr-attr]');
            for (var a = 0; a < attrEls.length; a++) {
              var ae = attrEls[a];
              var amap = (ae.__kbTrAttrMap || {});
              Object.keys(amap).forEach(function(name) {
                try { ae.setAttribute(name, amap[name].orig); } catch (err) {}
              });
              ae.removeAttribute('data-kb-tr-attr');
              try { delete ae.__kbTrAttrMap; } catch (err2) { ae.__kbTrAttrMap = null; }
            }
            if (window.__kbTrTitleId !== undefined && window.__kbTrTitleOriginal !== undefined) {
              try { document.title = window.__kbTrTitleOriginal; } catch (err3) {}
            }
            window.__kbTrTitleId = undefined;
            window.__kbTrOriginal = {};
            window.__kbTrDedupe = {};
            window.__kbTrNextId = 0;
            window.__kbTrApplied = {};
            window.__kbTrAutoRetryCount = {};
            window.__kbTrRetired = {};
            window.__kbTrApplying = false;
            window.__kbTrDirty = false;
            window.__kbTrDocToken = null;
            try { if (typeof window.__kbTextObserverCleanup === 'function') window.__kbTextObserverCleanup(); } catch (err4) {}
            window.__kbTextObserverCleanup = null;
            return true;
          } catch (e) {
            return false;
          }
        })()
    """.trimIndent()

    fun scanTextScript(
        reset: Boolean = true,
        includeAttrs: Boolean = false,
        includeTitle: Boolean = false,
        autoScope: Boolean = false,
        manual: Boolean = false,
        chromeSelector: String = TextRescanPolicy.CHROME_SELECTOR,
    ): String {
        val chrome = JSONObject.quote(chromeSelector)
        return """
            (function() {
              try {
                var doReset = $reset;
                var includeAttrs = $includeAttrs;
                var includeTitle = $includeTitle;
                var autoScope = $autoScope;
                var manual = $manual;
                var chromeSelector = $chrome;
                var retryLimit = ${TextRescanPolicy.AUTO_RETRY_LIMIT};
                var applyingFlag = !!window.__kbTrApplying;
                if (!window.__kbTrDocToken) {
                  window.__kbTrDocToken = 't' + Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
                }
                if (doReset) {
                  var markedR = document.querySelectorAll('[data-kb-tr]');
                  for (var mr = 0; mr < markedR.length; mr++) {
                    var oldR = markedR[mr];
                    if (oldR.__kbTrWrapped && oldR.parentNode) {
                      oldR.parentNode.replaceChild(document.createTextNode(oldR.__kbTrOriginalText || ''), oldR);
                    } else {
                      oldR.removeAttribute('data-kb-tr');
                      oldR.removeAttribute('data-kb-tr-state');
                    }
                  }
                  var attrR = document.querySelectorAll('[data-kb-tr-attr]');
                  for (var ar = 0; ar < attrR.length; ar++) {
                    var ael = attrR[ar];
                    var amapR = (ael.__kbTrAttrMap || {});
                    Object.keys(amapR).forEach(function(name) {
                      try { ael.setAttribute(name, amapR[name].orig); } catch (err) {}
                    });
                    ael.removeAttribute('data-kb-tr-attr');
                    ael.removeAttribute('data-kb-tr-state');
                    try { delete ael.__kbTrAttrMap; } catch (err2) { ael.__kbTrAttrMap = null; }
                  }
                  if (window.__kbTrTitleId !== undefined && window.__kbTrTitleOriginal !== undefined) {
                    try { document.title = window.__kbTrTitleOriginal; } catch (err3) {}
                  }
                  window.__kbTrTitleId = undefined;
                  window.__kbTrOriginal = {};
                  window.__kbTrDedupe = {};
                  window.__kbTrApplied = {};
                  window.__kbTrAutoRetryCount = {};
                  window.__kbTrRetired = {};
                  window.__kbTrNextId = 0;
                  window.__kbTrDirty = false;
                }
                if (!window.__kbTrOriginal) window.__kbTrOriginal = {};
                if (!window.__kbTrDedupe) window.__kbTrDedupe = {};
                if (!window.__kbTrApplied) window.__kbTrApplied = {};
                if (!window.__kbTrAutoRetryCount) window.__kbTrAutoRetryCount = {};
                if (!window.__kbTrRetired) window.__kbTrRetired = {};
                if (typeof window.__kbTrNextId !== 'number') window.__kbTrNextId = 0;
                var skipTags = {
                  SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEMPLATE: 1, TEXTAREA: 1, SVG: 1,
                  PRE: 1, CODE: 1, CANVAS: 1, VIDEO: 1, AUDIO: 1
                };
                var clockRe = /^[0-9]{1,2}[:.][0-9]{2}(\s?[ap]m)?$/i;
                var dateRe = /^[0-9]{1,2}[\/\-.]{1}[0-9]{1,2}[\/\-.]{1}[0-9]{2,4}$|^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;
                var relRe = /^[0-9]+\s*(detik|menit|jam|hari|minggu|bulan|tahun|sec|min|hour|day|week|month|year)s?\s+(lalu|yang lalu|ago)$/i;
                var counterRe = /^[0-9]+([.,][0-9]+)?\s*(rb|ribu|jt|juta|k|m|rbx|views?|tayangan|dibaca|komentar)?$/i;
                function norm(t) { return String(t || '').replace(/\s+/g, ' ').trim().toLowerCase(); }
                function isTickerText(t) {
                  var n = norm(t);
                  if (!n) return false;
                  return clockRe.test(n) || dateRe.test(n) || relRe.test(n) || counterRe.test(n);
                }
                function isTranslatable(t) {
                  var s = (t || '').replace(/\s+/g, ' ').trim();
                  if (s.length < 2) return false;
                  if (!/[A-Za-z\u00C0-\u02AF\u0370-\u1FFF\u3040-\u9FFF\uAC00-\uD7AF]/.test(s)) return false;
                  if (/^[0-9]+([.,:\/\-\s][0-9]+)*[%\s]*$/.test(s)) return false;
                  if (/^(https?:\/\/|www\.)\S+/i.test(s)) return false;
                  if (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(s)) return false;
                  return true;
                }
                // Hanya display/visibility/hidden yang dianggap tersembunyi; opacity:0 dan
                // content-visibility:auto tetap dipindai (teks bisa muncul belakangan).
                function hiddenAncestor(el) {
                  var p = el;
                  while (p && p !== document.documentElement) {
                    if (p.hidden) return true;
                    var st = window.getComputedStyle ? window.getComputedStyle(p) : null;
                    if (st && (st.display === 'none' || st.visibility === 'hidden' || st.visibility === 'collapse')) return true;
                    p = p.parentElement;
                  }
                  return false;
                }
                var stats = {
                  scanned: 0, alreadyDone: 0, hidden: 0, nonText: 0, tooShort: 0,
                  excludedTag: 0, excludedChrome: 0, dirty: 0, replaced: 0,
                  appliedTotal: Object.keys(window.__kbTrApplied).length, limitReached: 0,
                  skipped: {}
                };
                function skipStat(k) {
                  stats[k] = (stats[k] || 0) + 1;
                  stats.skipped[k] = (stats.skipped[k] || 0) + 1;
                }
                var newBlocks = [];
                var budgets = { count: 0, chars: 0, maxCount: 80, maxChars: 8000 };
                var more = false;
                var seenApplied = {};
                function budgetLeft() {
                  return budgets.count < budgets.maxCount && budgets.chars < budgets.maxChars;
                }
                function assign(normalized, forceFresh) {
                  if (!forceFresh && Object.prototype.hasOwnProperty.call(window.__kbTrDedupe, normalized)) {
                    var existing = window.__kbTrDedupe[normalized];
                    if (Object.prototype.hasOwnProperty.call(window.__kbTrApplied, existing) ||
                        document.querySelector('[data-kb-tr="' + existing + '"]')) {
                      return { id: existing, fresh: false };
                    }
                  }
                  if (!budgetLeft() || budgets.chars + normalized.length > budgets.maxChars) {
                    if (!budgetLeft() || budgets.chars + normalized.length > budgets.maxChars) more = true;
                    stats.limitReached = 1;
                    return null;
                  }
                  var id = String(window.__kbTrNextId);
                  window.__kbTrNextId = window.__kbTrNextId + 1;
                  window.__kbTrDedupe[normalized] = id;
                  budgets.count = budgets.count + 1;
                  budgets.chars = budgets.chars + normalized.length;
                  newBlocks.push({ id: parseInt(id, 10), text: normalized });
                  return { id: id, fresh: true };
                }
                function wrapNode(node, forceText, forceFresh) {
                  var parent = node.parentNode;
                  if (!parent) return false;
                  var el = node.parentElement || (parent.nodeType === 1 ? parent : null);
                  if (!el) return false;
                  if (hiddenAncestor(el)) { skipStat('hidden'); return false; }
                  var raw = forceText !== undefined ? forceText : (node.nodeValue || '');
                  var normalized = (raw || '').replace(/\s+/g, ' ').trim();
                  if (isTickerText(normalized)) { skipStat('nonText'); return false; }
                  if (!isTranslatable(normalized)) { skipStat('tooShort'); return false; }
                  if (autoScope) {
                    try {
                      if (el.closest && el.closest(chromeSelector)) { skipStat('excludedChrome'); return false; }
                    } catch (ce) {}
                  }
                  var key = norm(normalized);
                  if (autoScope && !manual && (window.__kbTrAutoRetryCount[key] || 0) >= retryLimit) {
                    stats.limitReached = 1;
                    return false;
                  }
                  if (manual) { window.__kbTrAutoRetryCount[key] = 0; }
                  var assigned = assign(normalized, forceFresh === true);
                  if (!assigned) return false;
                  var appliedForDup = !assigned.fresh ? window.__kbTrApplied[String(assigned.id)] : undefined;
                  var dupTranslated = !assigned.fresh && typeof appliedForDup === 'string' && appliedForDup.length > 0;
                  var span = document.createElement('span');
                  span.setAttribute('data-kb-tr', assigned.id);
                  span.setAttribute('data-kb-tr-state', (assigned.fresh || !dupTranslated) ? 'pending' : 'done');
                  span.__kbTrWrapped = true;
                  span.__kbTrOriginalText = raw;
                  span.textContent = dupTranslated ? appliedForDup : raw;
                  parent.replaceChild(span, node);
                  if (assigned.fresh) window.__kbTrOriginal[assigned.id] = normalized;
                  stats.scanned = stats.scanned + 1;
                  return true;
                }
                function rewrapDirty(node, dId) {
                  var newText = node.textContent || '';
                  var key = norm(newText);
                  if (autoScope && !manual && (window.__kbTrAutoRetryCount[key] || 0) >= retryLimit) {
                    seenApplied[dId] = true;
                    stats.limitReached = 1;
                    return;
                  }
                  if (manual) window.__kbTrAutoRetryCount[key] = 0;
                  if (node.__kbTrWrapped && node.parentNode) {
                    var tn = document.createTextNode(newText);
                    node.parentNode.replaceChild(tn, node);
                    var wrapped = wrapNode(tn, newText, true);
                    if (wrapped) {
                      window.__kbTrRetired[dId] = true;
                      seenApplied[dId] = true;
                      if (!manual) {
                        window.__kbTrAutoRetryCount[key] = (window.__kbTrAutoRetryCount[key] || 0) + 1;
                      }
                    }
                  } else {
                    seenApplied[dId] = true;
                    stats.alreadyDone++;
                  }
                }
                var visited = typeof WeakSet !== 'undefined' ? new WeakSet() : null;
                function walk(root) {
                  if (!root) return;
                  if (visited) {
                    if (visited.has(root)) return;
                    visited.add(root);
                  }
                  var nodes = root.childNodes || [];
                  for (var i = 0; i < nodes.length; i++) {
                    var node = nodes[i];
                    if (node.nodeType === 3) {
                      var pe = node.parentElement;
                      if (!pe || pe.tagName === 'TITLE') continue;
                      if (skipTags[pe.tagName]) { skipStat('excludedTag'); continue; }
                      if (pe.id === 'kb-tr-overlay-root' || pe.id === 'kb-reader') continue;
                      wrapNode(node);
                    } else if (node.nodeType === 1) {
                      var tag = node.tagName;
                      if (skipTags[tag]) { skipStat('excludedTag'); continue; }
                      if (node.id === 'kb-tr-overlay-root' || node.id === 'kb-reader') continue;
                      if (node.hasAttribute && node.hasAttribute('data-kb-tr')) {
                        var dId = node.getAttribute('data-kb-tr');
                        var state = node.getAttribute('data-kb-tr-state');
                        if (state === 'done') {
                          var appliedText = window.__kbTrApplied[dId];
                          if (appliedText !== undefined && node.textContent !== appliedText) {
                            // Node ditimpa teks baru (mis. SPA mengganti isi di tempat):
                            // lepaskan pembungkus lama dan bungkus ulang teks BARU.
                            stats.dirty++;
                            rewrapDirty(node, dId);
                          } else {
                            seenApplied[dId] = true;
                            stats.alreadyDone++;
                          }
                        } else if (node.__kbTrWrapped && node.textContent !== (node.__kbTrOriginalText || '')) {
                          // Node masih pending tetapi teksnya sudah ditimpa chapter baru.
                          stats.dirty++;
                          rewrapDirty(node, dId);
                        } else {
                          seenApplied[dId] = true;
                          stats.alreadyDone++;
                        }
                        continue;
                      }
                      if (node.shadowRoot) walk(node.shadowRoot);
                      if (tag === 'IFRAME') {
                        try { if (node.contentDocument) walk(node.contentDocument); } catch (fe) {}
                        continue;
                      }
                      walk(node);
                    }
                  }
                }
                walk(document);
                if (includeAttrs === true) {
                  var attrNames = ['placeholder', 'title', 'alt', 'aria-label'];
                  var els = document.querySelectorAll('input,textarea,img,[placeholder],[title],[alt],[aria-label]');
                  for (var ei = 0; ei < els.length; ei++) {
                    var e = els[ei];
                    if (e.id === 'kb-tr-overlay-root' || e.id === 'kb-reader') continue;
                    if (e.getAttribute && e.getAttribute('data-kb-tr')) continue;
                    var mappedAttrs = e.__kbTrAttrMap || {};
                    if (hiddenAncestor(e)) { skipStat('hidden'); continue; }
                    if (autoScope) {
                      try { if (e.closest && e.closest(chromeSelector)) { skipStat('excludedChrome'); continue; } } catch (ce2) {}
                    }
                    var names = attrNames.slice();
                    if (e.tagName === 'INPUT' && (e.type === 'button' || e.type === 'submit' || e.type === 'reset' || e.type === 'text' || e.type === 'search')) {
                      names.push('value');
                    }
                    for (var ni = 0; ni < names.length; ni++) {
                      var attr = names[ni];
                      if (!e.hasAttribute(attr)) continue;
                      if (Object.prototype.hasOwnProperty.call(mappedAttrs, attr)) {
                        if (mappedAttrs[attr] && mappedAttrs[attr].id !== undefined) {
                          seenApplied[String(mappedAttrs[attr].id)] = true;
                        }
                        continue;
                      }
                      var value = e.getAttribute(attr) || '';
                      var anorm = value.replace(/\s+/g, ' ').trim();
                      if (isTickerText(anorm) || !isTranslatable(anorm)) continue;
                      var aKey = norm(anorm);
                      if (autoScope && !manual && (window.__kbTrAutoRetryCount[aKey] || 0) >= retryLimit) continue;
                      if (manual) window.__kbTrAutoRetryCount[aKey] = 0;
                      var aAssigned = assign(anorm);
                      if (!aAssigned) continue;
                      e.setAttribute('data-kb-tr-attr', '1');
                      e.setAttribute('data-kb-tr-state', 'pending');
                      if (!e.__kbTrAttrMap) e.__kbTrAttrMap = {};
                      e.__kbTrAttrMap[attr] = { id: aAssigned.id, orig: value };
                      if (aAssigned.fresh) window.__kbTrOriginal[aAssigned.id] = anorm;
                      stats.scanned++;
                    }
                  }
                }
                if (includeTitle === true && (window.__kbTrTitleId === undefined || autoScope) && document.title) {
                  var titleNorm = document.title.replace(/\s+/g, ' ').trim();
                  if (isTickerText(titleNorm)) { /* skip ticker title */ }
                  else if (isTranslatable(titleNorm)) {
                    var tKey = norm(titleNorm);
                    var tState = window.__kbTrTitleId !== undefined && window.__kbTrApplied[window.__kbTrTitleId] !== undefined && document.title !== window.__kbTrApplied[window.__kbTrTitleId];
                    if (window.__kbTrTitleId === undefined || tState) {
                      if (!(autoScope && !manual && (window.__kbTrAutoRetryCount[tKey] || 0) >= retryLimit)) {
                        if (manual) window.__kbTrAutoRetryCount[tKey] = 0;
                        var oldTitleId = window.__kbTrTitleId;
                        var tAssigned = assign(titleNorm);
                        if (tAssigned) {
                          if (oldTitleId !== undefined && oldTitleId !== tAssigned.id) {
                            window.__kbTrRetired[String(oldTitleId)] = true;
                          }
                          window.__kbTrTitleId = tAssigned.id;
                          window.__kbTrTitleOriginal = titleNorm;
                          if (tAssigned.fresh) window.__kbTrOriginal[tAssigned.id] = titleNorm;
                          if (!manual) {
                            window.__kbTrAutoRetryCount[tKey] = (window.__kbTrAutoRetryCount[tKey] || 0) + 1;
                          }
                          stats.scanned++;
                        }
                      }
                    }
                  }
                }
                if (window.__kbTrTitleId !== undefined) seenApplied[String(window.__kbTrTitleId)] = true;
                var mappedEls = document.querySelectorAll('[data-kb-tr-attr]');
                for (var mi = 0; mi < mappedEls.length; mi++) {
                  var mm = mappedEls[mi].__kbTrAttrMap || {};
                  Object.keys(mm).forEach(function(n) {
                    if (mm[n] && mm[n].id !== undefined) seenApplied[String(mm[n].id)] = true;
                  });
                }
                var replaced = 0;
                Object.keys(window.__kbTrApplied).forEach(function(k) {
                  if (!window.__kbTrRetired[k] && !seenApplied[k] && !document.querySelector('[data-kb-tr="' + k + '"]')) replaced++;
                });
                stats.replaced = replaced;
                window.__kbTrDirty = false;
                return JSON.stringify({
                  newBlocks: newBlocks,
                  stats: stats,
                  more: more,
                  href: location.href,
                  token: window.__kbTrDocToken
                });
              } catch (e) {
                return JSON.stringify({
                  newBlocks: [],
                  stats: { scanned: 0, appliedTotal: 0, replaced: 0, limitReached: 0 },
                  more: false,
                  href: location.href,
                  token: window.__kbTrDocToken || null
                });
              }
            })()
        """.trimIndent()
    }

    fun domSignatureScript(): String = """
        (function() {
          try {
            if (!window.__kbTrDocToken) {
              window.__kbTrDocToken = 't' + Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
            }
            var body = document.body;
            var textLen = 0;
            if (body) {
              var t = body.innerText || body.textContent || '';
              textLen = t.length;
            }
            var candidates = document.querySelectorAll('h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,th,dt,dd,a,button,label,summary,legend').length;
            return JSON.stringify({
              candidates: candidates,
              textLen: textLen,
              ready: document.readyState !== 'loading',
              href: location.href,
              token: window.__kbTrDocToken
            });
          } catch (e) {
            return JSON.stringify({ candidates: 0, textLen: 0, ready: false, href: '', token: null });
          }
        })()
    """.trimIndent()

    fun textRescanObserverScript(
        throttleMs: Int = TextRescanPolicy.OBSERVER_THROTTLE_MS.toInt(),
        scrollThrottleMs: Int = TextRescanPolicy.SCROLL_THROTTLE_MS.toInt(),
    ): String = """
        (function() {
          try {
            if (typeof window.__kbTextObserverCleanup === 'function') {
              window.__kbTextObserverCleanup();
            }
            if (!window.__kbTrDocToken) {
              window.__kbTrDocToken = 't' + Date.now().toString(36) + Math.random().toString(36).slice(2, 8);
            }
            var lastMutation = 0;
            var lastScroll = 0;
            function markDirty() {
              if (window.__kbTrApplying) return;
              window.__kbTrDirty = true;
            }
            function inIgnored(node) {
              var el = node && node.nodeType === 1 ? node : (node && node.parentElement);
              if (!el) return false;
              if (el.id === 'kb-tr-overlay-root' || el.id === 'kb-reader') return true;
              if (el.closest && el.closest('#kb-tr-overlay-root,#kb-reader')) return true;
              return false;
            }
            var observer = new MutationObserver(function(mutations) {
              if (window.__kbTrApplying) return;
              var now = Date.now();
              for (var i = 0; i < mutations.length; i++) {
                var m = mutations[i];
                if (inIgnored(m.target)) continue;
                if (now - lastMutation < $throttleMs && window.__kbTrDirty) continue;
                lastMutation = now;
                markDirty();
                break;
              }
            });
            observer.observe(document.documentElement || document.body || document, {
              childList: true, subtree: true, characterData: true
            });
            function onScroll() {
              var now = Date.now();
              if (now - lastScroll < $scrollThrottleMs) return;
              lastScroll = now;
              markDirty();
            }
            var target = document;
            target.addEventListener('scroll', onScroll, true);
            window.__kbTrScrollHandler = onScroll;
            window.__kbTextObserverCleanup = function() {
              try { observer.disconnect(); } catch (e) {}
              try { target.removeEventListener('scroll', onScroll, true); } catch (e2) {}
              window.__kbTrScrollHandler = null;
              window.__kbTextObserverCleanup = null;
            };
            return JSON.stringify({ installed: true, dirty: !!window.__kbTrDirty, token: window.__kbTrDocToken });
          } catch (e) {
            return JSON.stringify({ installed: false, dirty: false, token: window.__kbTrDocToken || null });
          }
        })()
    """.trimIndent()

    fun removeTextRescanObserverScript(): String = """
        (function() {
          try {
            if (typeof window.__kbTextObserverCleanup === 'function') window.__kbTextObserverCleanup();
            window.__kbTextObserverCleanup = null;
            window.__kbTrScrollHandler = null;
            return true;
          } catch (e) {
            return false;
          }
        })()
    """.trimIndent()

    fun textRescanProbeScript(consume: Boolean = true): String = """
        (function() {
          try {
            var dirty = !!window.__kbTrDirty;
            var consume = $consume;
            if (consume) window.__kbTrDirty = false;
            return JSON.stringify({ dirty: dirty, href: location.href, token: window.__kbTrDocToken || null });
          } catch (e) {
            return JSON.stringify({ dirty: false, href: '', token: null });
          }
        })()
    """.trimIndent()

    fun parseTextScan(raw: String?): TextScanResult? {
        val decoded = decode(raw) ?: return null
        return try {
            val obj = JSONObject(decoded)
            val arr = obj.optJSONArray("newBlocks") ?: JSONArray()
            val blocks = mutableListOf<ScannedTextBlock>()
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val text = b.optString("text", "").trim()
                if (text.isEmpty() || !b.has("id")) continue
                blocks += ScannedTextBlock(b.optInt("id", -1), text)
            }
            val st = obj.optJSONObject("stats") ?: JSONObject()
            val skipped = mutableMapOf<String, Int>()
            st.optJSONObject("skipped")?.let { sk ->
                val keys = sk.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    skipped[k] = sk.optInt(k, 0)
                }
            }
            val stats = ScanStats(
                scanned = st.optInt("scanned", 0),
                alreadyDone = st.optInt("alreadyDone", 0),
                hidden = st.optInt("hidden", 0),
                nonText = st.optInt("nonText", 0),
                tooShort = st.optInt("tooShort", 0),
                excludedTag = st.optInt("excludedTag", 0),
                excludedChrome = st.optInt("excludedChrome", 0),
                dirty = st.optInt("dirty", 0),
                replaced = st.optInt("replaced", 0),
                appliedTotal = st.optInt("appliedTotal", 0),
                limitReached = st.optInt("limitReached", 0),
                skipped = skipped,
            )
            TextScanResult(
                newBlocks = blocks,
                stats = stats,
                more = obj.optBoolean("more", false),
                href = obj.optString("href", ""),
                token = if (obj.isNull("token")) null else obj.optString("token", "").ifEmpty { null },
            )
        } catch (e: Exception) {
            null
        }
    }

    fun parseDomSignature(raw: String?): DomSignature? {
        val decoded = decode(raw) ?: return null
        return try {
            val obj = JSONObject(decoded)
            DomSignature(
                candidates = obj.optInt("candidates", 0),
                textLen = obj.optInt("textLen", 0),
                ready = obj.optBoolean("ready", false),
                href = obj.optString("href", ""),
                token = if (obj.isNull("token")) null else obj.optString("token", null),
            )
        } catch (e: Exception) {
            null
        }
    }

    fun parseTextRescanProbe(raw: String?): TextRescanProbe {
        val decoded = decode(raw) ?: return TextRescanProbe(false, "", null, false)
        return try {
            val obj = JSONObject(decoded)
            TextRescanProbe(
                dirty = obj.optBoolean("dirty", false),
                href = obj.optString("href", ""),
                token = if (obj.isNull("token")) null else obj.optString("token", null),
                valid = true,
            )
        } catch (e: Exception) {
            TextRescanProbe(false, "", null, false)
        }
    }

    fun preparePlainTextScript(contentType: String = ""): String {
        val quotedType = org.json.JSONObject.quote(contentType.trim().lowercase())
        return """
            (function() {
              try {
                if (window.__kbPlainMode) {
                  var existing = document.getElementById('kb-reader');
                  if (existing) {
                    var existingSpans = existing.querySelectorAll('span');
                    window.__kbTrOriginal = {};
                    for (var s = 0; s < existingSpans.length; s++) {
                      existingSpans[s].setAttribute('data-kb-tr', String(s));
                      var originalHtml = window.__kbPlainOriginals && window.__kbPlainOriginals[String(s)];
                      window.__kbTrOriginal[String(s)] = originalHtml !== undefined ? originalHtml : existingSpans[s].innerHTML;
                    }
                  }
                  return JSON.stringify(window.__kbPlainBlocks || []);
                }
                if (!document.body) return 'null';
                var ct = $quotedType;
                var children = document.body.children || [];
                var pre = (children.length === 1 && children[0].tagName === 'PRE') ? children[0] : null;
                var outsideText = false;
                if (pre) {
                  var nodes = document.body.childNodes || [];
                  for (var n = 0; n < nodes.length; n++) {
                    var node = nodes[n];
                    if (node.nodeType === 3 && (node.textContent || '').replace(/\s+/g, '').length > 0) {
                      outsideText = true;
                    }
                  }
                }
                var isPlain = ct.indexOf('text/plain') === 0 || (pre !== null && !outsideText);
                if (!isPlain) return 'null';
                var raw = pre ? pre.textContent : (document.body.innerText || document.body.textContent || '');
                raw = raw.replace(/\r/g, '');
                var lines = raw.split('\n');
                var paras = [];
                var current = [];
                lines.forEach(function(line) {
                  if (line.trim().length === 0) {
                    if (current.length > 0) {
                      paras.push(current.join('\n').trim());
                      current = [];
                    }
                  } else {
                    current.push(line);
                  }
                });
                if (current.length > 0) paras.push(current.join('\n').trim());
                paras = paras.filter(function(text) { return text.length > 0; });
                window.__kbTrOriginal = {};
                window.__kbTrDedupe = {};
                window.__kbTrNextId = 0;
                window.__kbPlainOriginals = {};
                document.body.innerHTML = '';
                var reader = document.createElement('div');
                reader.id = 'kb-reader';
                paras.forEach(function(text, index) {
                  var span = document.createElement('span');
                  span.setAttribute('data-kb-tr', String(index));
                  span.textContent = text;
                  window.__kbTrOriginal[String(index)] = span.innerHTML;
                  window.__kbPlainOriginals[String(index)] = span.innerHTML;
                  reader.appendChild(span);
                });
                document.body.appendChild(reader);
                window.__kbPlainMode = true;
                window.__kbPlainBlocks = paras;
                return JSON.stringify(paras);
              } catch (e) {
                return 'null';
              }
            })()
        """.trimIndent()
    }

    fun plainTextThemeScript(theme: String, zoomPercent: Int): String {
        val quotedTheme = org.json.JSONObject.quote(theme.trim().lowercase())
        val zoom = zoomPercent.coerceIn(50, 300)
        return """
            (function() {
              try {
                var theme = $quotedTheme;
                var zoom = $zoom;
                var themes = {
                  default: { bg: '#ffffff', fg: '#1b1b1b' },
                  sepia: { bg: '#f4ecd8', fg: '#5b4636' },
                  dark: { bg: '#121212', fg: '#e8e8e8' }
                };
                var colors = themes[theme] || themes.default;
                document.documentElement.style.background = colors.bg;
                if (document.body) {
                  document.body.style.background = colors.bg;
                  document.body.style.color = colors.fg;
                }
                var reader = document.getElementById('kb-reader');
                var root = reader || document.body;
                if (root) {
                  root.style.background = colors.bg;
                  root.style.color = colors.fg;
                }
                var spans = document.querySelectorAll('#kb-reader [data-kb-tr]');
                for (var i = 0; i < spans.length; i++) {
                  spans[i].style.display = 'block';
                  spans[i].style.margin = '0 0 1em 0';
                  spans[i].style.fontSize = (zoom / 100 * 18) + 'px';
                  spans[i].style.lineHeight = '1.6';
                  spans[i].style.fontFamily = 'serif';
                }
                return true;
              } catch (e) {
                return false;
              }
            })()
        """.trimIndent()
    }

    fun parsePlainText(raw: String?): List<String>? {
        val direct = raw?.trim()
        if (direct.isNullOrEmpty() || direct == "null") return null
        val decoded = decode(raw) ?: return null
        val trimmed = decoded.trim()
        if (trimmed.isEmpty() || trimmed == "null") return null
        if (!trimmed.startsWith("[")) return null
        return try {
            val array = JSONArray(trimmed)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val text = array.optString(i, "").trim()
                if (text.isNotEmpty()) result += text
            }
            result
        } catch (e: Exception) {
            null
        }
    }

    fun collectImagesScript(): String = """
        (function() {
          try {
            var out = [];
            var seen = {};
            var MAX_CANVAS_PIXELS = 4000000;
            function allowed(src) {
              if (!src) return false;
              return src.indexOf('http://') === 0 || src.indexOf('https://') === 0 || src.indexOf('data:image/') === 0;
            }
            function mimeOf(src) {
              if (src.indexOf('data:') === 0) {
                var head = src.substring(5, src.indexOf(';') > 0 ? src.indexOf(';') : src.indexOf(','));
                return (head || '').toLowerCase();
              }
              var lower = src.split('?')[0].split('#')[0].toLowerCase();
              if (lower.slice(-4) === '.png') return 'image/png';
              if (lower.slice(-5) === '.webp') return 'image/webp';
              if (lower.slice(-4) === '.gif') return 'image/gif';
              if (lower.slice(-4) === '.svg' || lower.slice(-5) === '.svgz') return 'image/svg+xml';
              return 'image/jpeg';
            }
            function keyFor(src) {
              var h = 5381;
              for (var i = 0; i < src.length; i++) { h = ((h << 5) + h + src.charCodeAt(i)) | 0; }
              return 'kbimg-' + (h >>> 0).toString(36);
            }
            var imgs = Array.prototype.slice.call(document.images || []);
            var lazySelector = 'img[data-src], img[data-original], img[data-lazy-src], img[data-echo], img[data-url], img[data-lazy], img[data-srcset], picture source[srcset]';
            var extra = document.querySelectorAll(lazySelector);
            for (var e = 0; e < extra.length; e++) {
              var el = extra[e];
              if (el.tagName === 'IMG' && imgs.indexOf(el) < 0) imgs.push(el);
            }
            function largestFromSrcset(srcset) {
              if (!srcset) return '';
              var best = '';
              var bestScore = -1;
              var parts = srcset.split(',');
              for (var p = 0; p < parts.length; p++) {
                var bits = parts[p].trim().split(/\s+/);
                var url = bits[0];
                if (!url) continue;
                var score = 0;
                if (bits[1]) {
                  var m = bits[1].match(/^(\d+(?:\.\d+)?)(w|x)${'$'}/);
                  if (m) score = parseFloat(m[1]) * (m[2] === 'x' ? 10000 : 1);
                }
                if (score > bestScore) { bestScore = score; best = url; }
              }
              return best;
            }
            function fromPicture(img) {
              try {
                var pic = img.parentElement;
                if (!pic || pic.tagName !== 'PICTURE') return '';
                var sources = pic.querySelectorAll('source[srcset]');
                for (var s = 0; s < sources.length; s++) {
                  var candidate = largestFromSrcset(sources[s].getAttribute('srcset'));
                  if (candidate) return candidate;
                }
              } catch (err) {}
              return '';
            }
            function resolveSrc(img) {
              var lazy = img.getAttribute('data-src') || img.getAttribute('data-original') || img.getAttribute('data-lazy-src')
                || img.getAttribute('data-echo') || img.getAttribute('data-url') || img.getAttribute('data-lazy');
              if (allowed(lazy)) return lazy;
              var current = img.currentSrc || img.src || '';
              if (allowed(current)) return current;
              var largest = largestFromSrcset(img.getAttribute('srcset') || img.getAttribute('data-srcset'));
              if (allowed(largest)) return largest;
              var picture = fromPicture(img);
              if (allowed(picture)) return picture;
              return current;
            }
            function snapshot(img) {
              try {
                var w = img.naturalWidth || 0;
                var h = img.naturalHeight || 0;
                if (w <= 0 || h <= 0) return null;
                var scale = 1;
                if (w * h > MAX_CANVAS_PIXELS) {
                  scale = Math.sqrt(MAX_CANVAS_PIXELS / (w * h));
                }
                var canvas = document.createElement('canvas');
                canvas.width = Math.max(1, Math.round(w * scale));
                canvas.height = Math.max(1, Math.round(h * scale));
                var ctx = canvas.getContext('2d');
                if (!ctx) return null;
                ctx.drawImage(img, 0, 0, canvas.width, canvas.height);
                return canvas.toDataURL('image/jpeg', 0.85);
              } catch (err) {
                return null;
              }
            }
            function isVisible(el) {
              try {
                if (!el || !el.getClientRects) return false;
                var rects = el.getClientRects();
                if (!rects || rects.length === 0) return false;
                var r = el.getBoundingClientRect();
                var vw = window.innerWidth || document.documentElement.clientWidth || 0;
                var vh = window.innerHeight || document.documentElement.clientHeight || 0;
                return r.bottom > 0 && r.right > 0 && r.top < vh && r.left < vw;
              } catch (err) { return false; }
            }
            function push(entry, element) {
              if (!entry || seen[entry.src]) return;
              if (entry.width < 100 || entry.height < 100) return;
              var mime = entry.mime || mimeOf(entry.src);
              if (mime === 'image/svg+xml') return;
              seen[entry.src] = true;
              var key = entry.key;
              if (element) {
                if (!key) key = keyFor(entry.src);
                element.setAttribute('data-kb-img-key', key);
                element.setAttribute('data-kb-img', String(out.length));
              }
              out.push({
                src: entry.src,
                width: entry.width,
                height: entry.height,
                visible: entry.visible,
                key: key || keyFor(entry.src),
                mime: mime,
                likelyNonComic: entry.likelyNonComic,
                dataUrl: entry.dataUrl || null
              });
            }
            for (var i = 0; i < imgs.length; i++) {
              var img = imgs[i];
              var src = resolveSrc(img);
              if (!allowed(src)) continue;
              var w = img.naturalWidth || 0;
              var h = img.naturalHeight || 0;
              if ((w <= 0 || h <= 0) && src.indexOf('data:image/') !== 0) continue;
              if (w <= 0) w = img.width || 0;
              if (h <= 0) h = img.height || 0;
              var mime = mimeOf(src);
              var always = w / Math.max(1, h);
              var likelyNonComic = Math.max(w, h) <= 128 || always >= 6 || always <= 1 / 6;
              var dataUrl = null;
              if (src.indexOf('data:image/') === 0) {
                dataUrl = src;
              } else {
                var current = img.currentSrc || img.src || '';
                if (current.indexOf('blob:') === 0) dataUrl = snapshot(img);
              }
              push({
                src: src, width: w, height: h, visible: isVisible(img),
                key: img.getAttribute('data-kb-img-key') || '', mime: mime,
                likelyNonComic: likelyNonComic, dataUrl: dataUrl
              }, img);
            }
            var bgEls = document.querySelectorAll('[style*="background"]');
            for (var b = 0; b < bgEls.length; b++) {
              var bel = bgEls[b];
              if (bel.id === 'kb-tr-overlay-root' || bel.closest && bel.closest('[data-kb-tr]')) continue;
              var bg = window.getComputedStyle ? window.getComputedStyle(bel).backgroundImage : (bel.style.backgroundImage || '');
              if (!bg || bg.indexOf('url(') < 0) continue;
              var re = /url\((['"]?)(.*?)\1\)/g;
              var match;
              while ((match = re.exec(bg)) !== null) {
                var bgSrc = match[2];
                if (!allowed(bgSrc)) continue;
                var rect = bel.getBoundingClientRect ? bel.getBoundingClientRect() : { width: 0, height: 0 };
                var bw = Math.round(rect.width || bel.offsetWidth || 0);
                var bh = Math.round(rect.height || bel.offsetHeight || 0);
                var ratio = bw / Math.max(1, bh);
                push({
                  src: bgSrc, width: bw, height: bh, visible: isVisible(bel),
                  key: keyFor(bgSrc), mime: mimeOf(bgSrc),
                  likelyNonComic: Math.max(bw, bh) <= 128 || ratio >= 6 || ratio <= 1 / 6,
                  dataUrl: null
                }, bel);
              }
            }
            return JSON.stringify(out);
          } catch (e) {
            return JSON.stringify([]);
          }
        })()
    """.trimIndent()

    /** Pengamat DOM dinamis: gambar lazy baru / selesai dimuat, di-throttle 1.000-1.500 ms. */
    fun dynamicImageObserverScript(): String = """
        (function() {
          try {
            var THROTTLE_MS = 1200;
            if (window.__kbImgObserverCleanup) {
              try { window.__kbImgObserverCleanup(); } catch (e) {}
              window.__kbImgObserverCleanup = null;
            }
            var timer = null;
            var onDirty = false;
            function dirty() {
              onDirty = true;
              if (timer !== null) return;
              timer = setTimeout(function() {
                timer = null;
                if (!onDirty) return;
                onDirty = false;
                if (typeof window.__kbImageCollect === 'function') {
                  try { window.__kbImageCollect(); } catch (e) {}
                }
              }, THROTTLE_MS);
            }
            var mo = null;
            if (window.MutationObserver && document.body) {
              mo = new MutationObserver(function(records) {
                for (var i = 0; i < records.length; i++) {
                  var t = records[i].target;
                  if (t && t.id === 'kb-tr-overlay-root') continue;
                  if (t && t.closest && (t.closest('#kb-tr-overlay-root') || t.closest('[data-kb-tr]'))) continue;
                  dirty();
                  return;
                }
              });
              mo.observe(document.body, { childList: true, subtree: true, attributes: true, attributeFilter: ['src', 'srcset', 'style', 'data-src', 'data-echo', 'data-url'] });
            }
            document.addEventListener('load', dirty, true);
            window.addEventListener('scroll', dirty, true);
            window.__kbImgObserverCleanup = function() {
              if (mo) mo.disconnect();
              document.removeEventListener('load', dirty, true);
              window.removeEventListener('scroll', dirty, true);
              if (timer !== null) clearTimeout(timer);
              timer = null;
            };
            return true;
          } catch (e) { return false; }
        })()
    """.trimIndent()

    fun removeDynamicImageObserverScript(): String = """
        (function() {
          try {
            if (window.__kbImgObserverCleanup) {
              try { window.__kbImgObserverCleanup(); } catch (e) {}
              window.__kbImgObserverCleanup = null;
            }
            return true;
          } catch (e) { return false; }
        })()
    """.trimIndent()

    fun applyImageOverlayScript(overlays: List<PageImageOverlay>): String {
        val items = JSONArray()
        overlays.forEach { overlay ->
            val blocks = JSONArray()
            overlay.blocks.forEach { block ->
                blocks.put(
                    JSONObject()
                        .put("left", block.rect.left.toDouble())
                        .put("top", block.rect.top.toDouble())
                        .put("right", block.rect.right.toDouble())
                        .put("bottom", block.rect.bottom.toDouble())
                        .put("text", block.translated)
                        .put("darkBubble", block.darkBubble),
                )
            }
            items.put(JSONObject().put("src", overlay.src).put("index", overlay.index).put("key", overlay.key).put("blocks", blocks))
        }
        return """
            (function() {
              try {
                var items = $items;
                function cleanup() {
                  if (window.__kbTrOverlayCleanup) {
                    try { window.__kbTrOverlayCleanup(); } catch (e) {}
                    window.__kbTrOverlayCleanup = null;
                  }
                  var old = document.getElementById('kb-tr-overlay-root');
                  if (old && old.parentNode) old.parentNode.removeChild(old);
                }
                cleanup();
                if (!items || items.length === 0) return true;
                var root = document.createElement('div');
                root.id = 'kb-tr-overlay-root';
                root.style.position = 'fixed';
                root.style.left = '0';
                root.style.top = '0';
                root.style.width = '100%';
                root.style.height = '100%';
                root.style.pointerEvents = 'none';
                root.style.zIndex = '2147483000';
                root.style.overflow = 'hidden';
                if (document.body) document.body.appendChild(root);
                var MIN_FONT_PX = 9;
                var MAX_FONT_PX = 28;
                function fitFontSize(div, height) {
                  var size = Math.max(MIN_FONT_PX, Math.min(MAX_FONT_PX, height * 0.42));
                  div.style.fontSize = size + 'px';
                  var guard = 0;
                  while (div.scrollHeight > height + 1 && size > MIN_FONT_PX && guard < 16) {
                    size = Math.max(MIN_FONT_PX, size - 1);
                    div.style.fontSize = size + 'px';
                    guard++;
                  }
                  return size;
                }
                function render() {
                  root.innerHTML = '';
                  var vv = window.visualViewport;
                  var offX = vv ? vv.offsetLeft : 0;
                  var offY = vv ? vv.offsetTop : 0;
                  var imgs = document.querySelectorAll('img[data-kb-img-key], img[data-kb-img], [data-kb-img-key]');
                  for (var k = 0; k < items.length; k++) {
                    var item = items[k];
                    for (var i = 0; i < imgs.length; i++) {
                      var img = imgs[i];
                      var src = img.currentSrc || img.src || '';
                      var marked = img.getAttribute('data-kb-img');
                      var keyed = img.getAttribute('data-kb-img-key');
                      var indexMatch = item.key && keyed && keyed === item.key;
                      if (!indexMatch && item.index >= 0 && marked === String(item.index)) indexMatch = true;
                      if (!indexMatch && src && src === item.src) indexMatch = true;
                      if (!indexMatch) continue;
                      var rect = img.getBoundingClientRect();
                      if (rect.width <= 0 || rect.height <= 0) continue;
                      var viewportTop = rect.top + (window.scrollY ? 0 : 0);
                      for (var b = 0; b < item.blocks.length; b++) {
                        var block = item.blocks[b];
                        var left = rect.left + offX + (block.left / 1000) * rect.width;
                        var top = rect.top + offY + (block.top / 1000) * rect.height;
                        var width = ((block.right - block.left) / 1000) * rect.width;
                        var height = ((block.bottom - block.top) / 1000) * rect.height;
                        if (width <= 1 || height <= 1) continue;
                        var div = document.createElement('div');
                        div.className = 'kb-tr-overlay-block';
                        div.style.position = 'fixed';
                        div.style.left = left + 'px';
                        div.style.top = top + 'px';
                        div.style.width = width + 'px';
                        div.style.height = height + 'px';
                        var darkBubble = !!block.darkBubble;
                        div.style.background = darkBubble ? 'rgba(17,17,17,0.92)' : 'rgba(255,255,255,0.92)';
                        div.style.color = darkBubble ? '#f5f5f5' : '#111111';
                        div.style.fontWeight = darkBubble ? '600' : '500';
                        div.style.lineHeight = '1.1';
                        div.style.overflow = 'hidden';
                        div.style.display = 'flex';
                        div.style.alignItems = 'center';
                        div.style.justifyContent = 'center';
                        div.style.textAlign = 'center';
                        div.style.pointerEvents = 'none';
                        div.style.boxSizing = 'border-box';
                        div.textContent = block.text;
                        root.appendChild(div);
                        fitFontSize(div, height);
                      }
                    }
                  }
                }
                render();
                var scheduled = false;
                function schedule() {
                  if (scheduled) return;
                  scheduled = true;
                  var raf = window.requestAnimationFrame || function(fn) { return setTimeout(fn, 16); };
                  raf(function() { scheduled = false; render(); });
                }
                window.addEventListener('scroll', schedule, true);
                window.addEventListener('resize', schedule);
                var vv = window.visualViewport;
                if (vv) {
                  vv.addEventListener('resize', schedule);
                  vv.addEventListener('scroll', schedule);
                }
                var observer = null;
                if (window.ResizeObserver) {
                  observer = new ResizeObserver(schedule);
                  if (document.body) observer.observe(document.body);
                }
                window.__kbTrOverlayCleanup = function() {
                  window.removeEventListener('scroll', schedule, true);
                  window.removeEventListener('resize', schedule);
                  if (vv) {
                    vv.removeEventListener('resize', schedule);
                    vv.removeEventListener('scroll', schedule);
                  }
                  if (observer) observer.disconnect();
                };
                return true;
              } catch (e) {
                return false;
              }
            })()
        """.trimIndent()
    }

    fun removeImageOverlayScript(): String = """
        (function() {
          try {
            if (window.__kbTrOverlayCleanup) {
              try { window.__kbTrOverlayCleanup(); } catch (e) {}
              window.__kbTrOverlayCleanup = null;
            }
            var node = document.getElementById('kb-tr-overlay-root');
            if (node && node.parentNode) node.parentNode.removeChild(node);
            return true;
          } catch (e) {
            return false;
          }
        })()
    """.trimIndent()

    fun parseTextBlocks(raw: String?): List<String> {
        val decoded = decode(raw) ?: return emptyList()
        return try {
            val array = JSONArray(decoded)
            val result = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val text = array.optString(i, "").trim()
                if (text.isNotEmpty()) result += text
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun parseImages(raw: String?): List<PageImage> {
        val decoded = decode(raw) ?: return emptyList()
        return try {
            val array = JSONArray(decoded)
            val result = mutableListOf<PageImage>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawSrc = obj.optString("src").trim()
                val dataUrl = obj.optString("dataUrl", "").trim()
                val src = when {
                    rawSrc.startsWith("http://") || rawSrc.startsWith("https://") -> rawSrc
                    rawSrc.startsWith("data:image/") -> rawSrc
                    rawSrc.startsWith("blob:") && dataUrl.startsWith("data:image/") -> dataUrl
                    else -> continue
                }
                val width = obj.optInt("width", 0)
                val height = obj.optInt("height", 0)
                if (width < 100 || height < 100) continue
                val visible = if (obj.has("visible")) obj.optBoolean("visible", true) else true
                val key = obj.optString("key", "").trim()
                val mime = obj.optString("mime", "").trim().lowercase().ifEmpty { null }
                    ?: dataUrlMime(src)
                    ?: mimeFromExtension(src)
                if (mime == "image/svg+xml") continue
                val likely = obj.optBoolean(
                    "likelyNonComic",
                    likelyNonComic(width, height),
                )
                result += PageImage(src, width, height, visible, key, likely, mime)
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Cek penanda DOM hasil terjemahan untuk bfcache/navigasi ulang (tanpa mengubah halaman). */
    fun domMarkerScript(): String = """
(function(){
  try {
    var text = document.querySelectorAll('[data-kb-tr]').length > 0;
    var overlay = !!document.getElementById('kb-tr-overlay-root');
    return JSON.stringify({hasText: text, hasImage: overlay});
  } catch (e) { return JSON.stringify({hasText: false, hasImage: false}); }
})()
""".trimIndent()

    fun parseDomMarker(raw: String?): DomMarkerState {
        val decoded = decode(raw) ?: return DomMarkerState()
        return try {
            val obj = JSONObject(decoded)
            DomMarkerState(
                hasText = obj.optBoolean("hasText", false),
                hasImage = obj.optBoolean("hasImage", false),
            )
        } catch (e: Exception) {
            DomMarkerState()
        }
    }

    private fun dataUrlMime(src: String): String? {
        if (!src.startsWith("data:image/")) return null
        val slash = src.indexOf('/')
        val semi = src.indexOf(';').takeIf { it > 0 } ?: src.indexOf(',')
        if (slash < 0 || semi <= slash) return null
        return src.substring(5, semi).lowercase()
    }

    private fun mimeFromExtension(src: String): String? {
        val path = src.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".png") -> "image/png"
            path.endsWith(".webp") -> "image/webp"
            path.endsWith(".gif") -> "image/gif"
            path.endsWith(".svg") || path.endsWith(".svgz") -> "image/svg+xml"
            path.endsWith(".bmp") -> "image/bmp"
            path.endsWith(".jpg") || path.endsWith(".jpeg") -> "image/jpeg"
            else -> null
        }
    }

    fun likelyNonComic(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return true
        val ratio = width.toFloat() / height.toFloat()
        return maxOf(width, height) <= 128 || ratio >= 6f || ratio <= 1f / 6f
    }

    private fun decode(raw: String?): String? {
        val value = raw?.trim() ?: return null
        if (value.isEmpty() || value == "null") return null
        return try {
            when (val token = JSONTokener(value).nextValue()) {
                is String -> token
                is JSONArray -> token.toString()
                is JSONObject -> token.toString()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}
