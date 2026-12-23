// Suppress unsolicited script windows. Leave links, user-initiated sign-in,
// payments and navigation of the current browsing context to Gecko.
(() => {
  const open = window.open;
  if (typeof open !== "function" || !navigator.userActivation) return;
  window.open = function(...args) {
    const target = typeof args[1] === "string" ? args[1].toLowerCase() : "";
    if (!["_self", "_top", "_parent"].includes(target) && !navigator.userActivation.isActive) return null;
    return Reflect.apply(open, this, args);
  };
})();
