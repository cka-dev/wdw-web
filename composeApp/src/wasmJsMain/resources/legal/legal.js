(function () {
  var STORAGE_KEY = 'wdw_legal_color_scheme';
  var APP_DARK_KEY = 'wdw_dark_mode';
  var meta = document.querySelector('meta[name="color-scheme"]');
  var mediaQuery = typeof window.matchMedia === 'function'
    ? window.matchMedia('(prefers-color-scheme: dark)')
    : null;

  function getSystemScheme() {
    return mediaQuery && mediaQuery.matches ? 'dark' : 'light';
  }

  function readStoredScheme() {
    try {
      var explicit = localStorage.getItem(STORAGE_KEY);
      if (explicit === 'light' || explicit === 'dark') {
        return explicit;
      }
      var appDark = localStorage.getItem(APP_DARK_KEY);
      if (appDark === 'false') return 'light';
      if (appDark === 'true') return 'dark';
    } catch (_err) {
      // Storage blocked or unavailable; fall back to system preference.
    }
    return null;
  }

  function applyScheme(scheme) {
    if (!meta) return;
    meta.setAttribute('content', scheme === 'light' || scheme === 'dark' ? scheme : 'light dark');
  }

  function updateToggleLabel(btn) {
    if (!btn) return;
    var rendered = readStoredScheme() || getSystemScheme();
    var target = rendered === 'dark' ? 'light' : 'dark';
    btn.setAttribute('aria-label', 'Switch to ' + target + ' theme');
  }

  var toggleBtn = document.getElementById('wdw-theme-toggle');
  if (toggleBtn) {
    updateToggleLabel(toggleBtn);
    toggleBtn.addEventListener('click', function () {
      var rendered = readStoredScheme() || getSystemScheme();
      var target = rendered === 'dark' ? 'light' : 'dark';
      var system = getSystemScheme();
      try {
        if (target === system) {
          localStorage.removeItem(STORAGE_KEY);
          // Only clear app key if it would otherwise force the opposite scheme
          var appDark = localStorage.getItem(APP_DARK_KEY);
          if ((appDark === 'false' && system === 'dark') || (appDark === 'true' && system === 'light')) {
            localStorage.setItem(APP_DARK_KEY, String(system === 'dark'));
          }
          applyScheme(null);
        } else {
          localStorage.setItem(STORAGE_KEY, target);
          applyScheme(target);
        }
      } catch (_err) {
        applyScheme(target);
      }
      updateToggleLabel(toggleBtn);
    });
  }

  if (mediaQuery && typeof mediaQuery.addEventListener === 'function') {
    mediaQuery.addEventListener('change', function () {
      updateToggleLabel(toggleBtn);
    });
  }

  window.addEventListener('storage', function (event) {
    if (event.key === STORAGE_KEY || event.key === APP_DARK_KEY || event.key === null) {
      applyScheme(readStoredScheme());
      updateToggleLabel(toggleBtn);
    }
  });

  var copyEmailBtn = document.getElementById('wdw-copy-email');
  var copyStatus = document.getElementById('wdw-copy-status');
  if (copyEmailBtn && copyStatus) {
    copyEmailBtn.addEventListener('click', function () {
      var email = copyEmailBtn.getAttribute('data-email') || 'info@winedownwednesday.net';
      if (navigator.clipboard && typeof navigator.clipboard.writeText === 'function') {
        navigator.clipboard.writeText(email).then(
          function () {
            copyStatus.textContent = 'Copied ' + email + ' to your clipboard.';
          },
          function () {
            copyStatus.textContent = 'Email address: ' + email;
          }
        );
      } else {
        copyStatus.textContent = 'Email address: ' + email;
      }
    });
  }
})();
