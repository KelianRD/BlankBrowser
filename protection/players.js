(() => {
  const seen = new WeakSet();
  const cast = "google-cast-launcher,media-cast-button,.ytp-remote-button,.jw-icon-cast,.vjs-chromecast-button,.shaka-cast-button,[aria-label='Cast' i],[aria-label='Cast to device' i]";
  function update(media) {
    if (!media.hasAttribute("disableremoteplayback")) media.setAttribute("disableremoteplayback", "");
    if (!media.controlsList?.contains("noremoteplayback")) media.controlsList?.add("noremoteplayback");
    media.setAttribute("x-webkit-airplay", "deny");
  }
  function visit(node) {
    if (node.matches?.("video,audio")) update(node);
    if (node.matches?.(cast)) node.style.setProperty("display", "none", "important");
    if (node.shadowRoot) observe(node.shadowRoot);
  }
  function scan(root) {
    if (root.nodeType === 1) visit(root);
    root.querySelectorAll?.("video,audio,video-js,media-player,media-controller,media-control-bar," + cast)
      .forEach(visit);
  }
  function observe(root) {
    if (seen.has(root)) return;
    seen.add(root);
    new MutationObserver(changes => {
      for (const change of changes) {
        if (change.type === "attributes") visit(change.target);
        else for (const node of change.addedNodes) if (node.nodeType === 1) scan(node);
      }
    }).observe(root, { subtree: true, childList: true, attributeFilter: ["controlslist","disableremoteplayback"] });
    scan(root);
  }
  observe(document);
  document.addEventListener("play", e => {
    if (e.target.matches?.("video,audio")) update(e.target);
  }, true);
})();
