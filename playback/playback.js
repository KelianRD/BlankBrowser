/* Adapted from Mozilla webcompat intervention 2060611, MPL 2.0.
 * https://mozilla.org/MPL/2.0/ */
(() => {
  "use strict";
  const page = document.wrappedJSObject;
  if (!page || page.__firefoxBackgroundVideoPlayback) return;
  // Limit visibility overrides to active playback. The engine's real visibility
  // still controls video decoding, audio focus and Android media controls.
  const playing = () => Array.from(document.querySelectorAll("video,audio"))
    .filter(media => !media.paused && !media.ended);
  const keepPlaying = () => document.hidden && playing().length > 0;
  Object.defineProperties(page, {
    hidden: { configurable: true, get: exportFunction(() => keepPlaying() ? false : document.hidden, page) },
    visibilityState: { configurable: true, get: exportFunction(() => keepPlaying() ? "visible" : document.visibilityState, page) }
  });
  window.addEventListener("visibilitychange", event => {
    if (!keepPlaying()) return;
    if (document.inAndroidPipMode) {
      for (const media of playing()) media.pause();
      return;
    }
    event.stopImmediatePropagation();
  }, true);
})();
