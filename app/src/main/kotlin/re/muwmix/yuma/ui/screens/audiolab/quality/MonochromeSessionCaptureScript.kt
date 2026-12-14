/*
 * Yuma Player (2026)
 * © Rukamori — github.com/rukamori
 * © MuwMix — github.com/muwmx
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package re.muwmix.yuma.ui.screens.audiolab.quality

internal object MonochromeSessionCaptureScript {
    const val BRIDGE_NAME = "YumaMonoSessionBridge"

    val SOURCE = """
        (function() {
          try {
            var re = /([0-9]{10}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,})/;
            function emit(raw) {
              if (!raw) return false;
              var s = String(raw), m = s.match(re);
              if (!m) return false;
              var exp = 0;
              try { var p = JSON.parse(s); if (p && p.expires) exp = Number(p.expires) || 0; } catch (_) {}
              if (window.$BRIDGE_NAME && window.$BRIDGE_NAME.onSession) {
                window.$BRIDGE_NAME.onSession(m[1], String(exp));
              }
              return true;
            }
            function scan() {
              try {
                if (emit(window.localStorage.getItem('playback-session'))) return;
                for (var i = 0; i < window.localStorage.length; i++) {
                  var k = window.localStorage.key(i);
                  if (k && emit(window.localStorage.getItem(k))) return;
                }
              } catch (_) {}
            }
            if (!window.__yumaMonoHooked) {
              window.__yumaMonoHooked = true;
              try {
                var origSet = Storage.prototype.setItem;
                Storage.prototype.setItem = function(k, v) { origSet.apply(this, arguments); emit(v); };
              } catch (_) {}
              try {
                var origFetch = window.fetch;
                if (origFetch) {
                  window.fetch = function() {
                    var p = origFetch.apply(this, arguments);
                    try {
                      var u = String(arguments[0] && arguments[0].url ? arguments[0].url : arguments[0] || '');
                      if (u.indexOf('/session') !== -1) {
                        p.then(function(r) { r.clone().text().then(emit).catch(function() {}); }).catch(function() {});
                      }
                    } catch (_) {}
                    return p;
                  };
                }
              } catch (_) {}
            }
            scan();
          } catch (_) {}
        })();
    """.trimIndent()
}
