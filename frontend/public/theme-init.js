// Applies the last known theme before React renders to avoid a light/dark flash.
// External file (not inline) so the Content-Security-Policy can stay script-src 'self'.
(function () {
  try {
    var stored = localStorage.getItem('devforge.theme');
    var dark =
      stored === 'DARK' ||
      ((stored === null || stored === 'SYSTEM') &&
        window.matchMedia('(prefers-color-scheme: dark)').matches);
    document.documentElement.classList.toggle('dark', dark);
  } catch (e) {
    /* storage unavailable: fall back to light */
  }
})();
