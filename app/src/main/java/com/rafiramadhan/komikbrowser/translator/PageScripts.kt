package com.rafiramadhan.komikbrowser.translator

import org.json.JSONArray
import org.json.JSONTokener

object PageScripts {
    fun collectTextScript(): String = """
        (function() {
          try {
            var saved = window.__kbTrOriginal || {};
            Object.keys(saved).forEach(function(id) {
              var old = document.querySelector('[data-kb-tr="' + id + '"]');
              if (old) {
                old.innerHTML = saved[id];
                old.removeAttribute('data-kb-tr');
              }
            });
            window.__kbTrOriginal = {};
            var selector = 'h1,h2,h3,h4,h5,h6,p,li,blockquote,figcaption,td,th,dt,dd';
            var nodes = Array.prototype.slice.call(document.querySelectorAll(selector));
            var leaves = Array.prototype.slice.call(document.body ? document.body.querySelectorAll('div,span') : []);
            leaves.forEach(function(el) {
              if (el.children.length === 0 && (el.textContent || '').trim().length >= 2) nodes.push(el);
            });
            var skipTags = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, PRE: 1, CODE: 1 };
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
              while (p && p !== document.body) {
                if (skipTags[p.tagName]) return true;
                p = p.parentElement;
              }
              return false;
            }
            var chosen = [];
            var total = 0;
            nodes.forEach(function(el) {
              if (!el || el.getAttribute('data-kb-tr')) return;
              if (chosen.indexOf(el) >= 0) return;
              for (var i = 0; i < chosen.length; i++) {
                if (chosen[i].contains(el) || el.contains(chosen[i])) return;
              }
              if (!visible(el) || skipped(el)) return;
              var text = (el.textContent || '').replace(/\s+/g, ' ').trim();
              if (text.length < 2) return;
              if (chosen.length >= 80 || total + text.length > 8000) return;
              chosen.push(el);
              total += text.length;
            });
            var texts = [];
            chosen.forEach(function(el, index) {
              var id = String(index);
              el.setAttribute('data-kb-tr', id);
              window.__kbTrOriginal[id] = el.innerHTML;
              texts.push((el.textContent || '').replace(/\s+/g, ' ').trim());
            });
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
                var els = document.querySelectorAll('[data-kb-tr]');
                for (var i = 0; i < els.length; i++) {
                  var el = els[i];
                  var id = parseInt(el.getAttribute('data-kb-tr'), 10);
                  if (!isNaN(id) && id >= 0 && id < translations.length) {
                    var text = translations[id];
                    if (typeof text === 'string' && text.length > 0) el.textContent = text;
                  }
                }
                return true;
              } catch (e) {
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
              var id = el.getAttribute('data-kb-tr');
              if (id !== null && Object.prototype.hasOwnProperty.call(saved, id)) {
                el.innerHTML = saved[id];
              }
              el.removeAttribute('data-kb-tr');
            }
            window.__kbTrOriginal = {};
            return true;
          } catch (e) {
            return false;
          }
        })()
    """.trimIndent()

    fun collectImagesScript(): String = """
        (function() {
          try {
            var out = [];
            var seen = {};
            var imgs = document.images || [];
            for (var i = 0; i < imgs.length; i++) {
              var img = imgs[i];
              var src = img.currentSrc || img.src || '';
              if (src.indexOf('http://') !== 0 && src.indexOf('https://') !== 0) continue;
              var w = img.naturalWidth || 0;
              var h = img.naturalHeight || 0;
              if (w < 100 || h < 100) continue;
              if (seen[src]) continue;
              if (img.getClientRects && img.getClientRects().length === 0) continue;
              seen[src] = true;
              out.push({ src: src, width: w, height: h });
              if (out.length >= 40) break;
            }
            return JSON.stringify(out);
          } catch (e) {
            return JSON.stringify([]);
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
                val src = obj.optString("src").trim()
                val width = obj.optInt("width", 0)
                val height = obj.optInt("height", 0)
                if (!src.startsWith("http://") && !src.startsWith("https://")) continue
                if (width < 100 || height < 100) continue
                result += PageImage(src, width, height)
            }
            result
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun decode(raw: String?): String? {
        val value = raw?.trim() ?: return null
        if (value.isEmpty() || value == "null") return null
        return try {
            when (val token = JSONTokener(value).nextValue()) {
                is String -> token
                is JSONArray -> token.toString()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}
