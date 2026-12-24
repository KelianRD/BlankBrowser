// Isolated top-frame content script. Never evaluate page or provider instructions.
(() => {
  let port, attempts = 0, last = "", expires = 0, selectedPage = "", retry;
  const blocked = () => document.querySelector('input[type=password],input[autocomplete=one-time-code],iframe[src*="captcha" i],.g-recaptcha,[data-sitekey],input[autocomplete^="cc-"]');
  const editable = 'input,textarea,select,form,[contenteditable],[role=textbox]';
  const skip = editable + ',nav,footer,aside,script,style,noscript,[hidden],[aria-hidden=true],[role=navigation],[role=banner],.ad,.ads,.advertisement,[data-ad-slot]';
  function selection() {
    const s = getSelection();
    if (!s || s.isCollapsed || !s.rangeCount || document.activeElement?.matches(editable)) return "";
    const el = s.anchorNode?.parentElement;
    if (!el || el.closest(editable) || s.focusNode?.parentElement?.closest(editable)) return "";
    const range = s.getRangeAt(0);
    const parent = range.commonAncestorContainer;
    if (parent.nodeType === Node.ELEMENT_NODE && parent.querySelector(editable)) return "";
    return s.toString().trim().slice(0, 10000);
  }
  document.addEventListener("selectionchange", () => {
    if (!port) return;
    if (document.activeElement?.closest(editable) || blocked()) { last = ""; return; }
    const value = selection();
    if (value) { last = value; selectedPage = location.href; expires = Date.now() + 45000; }
  });
  function article() {
    const source = document.querySelector('article, main, [role=main]') || document.body;
    const out = [];
    let section = 1, total = 0, count = 0;
    for (const n of source.querySelectorAll("h1,h2,h3,h4,p,li,blockquote,pre,td,th,figcaption")) {
      if (++count > 3000 || total > 110000) break;
      if (n.closest(skip) || n.querySelector(skip) || n.parentElement?.closest("li,blockquote,pre,td,th") || !n.getClientRects().length) continue;
      const text = n.innerText?.trim().replace(/\s+/g," ").slice(0,6000);
      if (!text || text.length < 2) continue;
      if (/^H/.test(n.tagName) && total) section++;
      out.push("[Section " + section + "] " + text);
      total += text.length;
    }
    return out.join("\n");
  }
  function fill(field, value) {
    // Limit this to empty, plain, nonsensitive text inputs. No clicks, key events or submissions.
    if (location.protocol !== "https:" || !field || !value || value.length > 200) throw Error("unsafe");
    const plain = s => (s || "").trim().toLowerCase();
    const matches = Array.from(document.querySelectorAll("input")).filter(e =>
      e.type === "text" && !e.disabled && !e.readOnly && !e.value && e.getClientRects().length &&
      [e.name,e.id,e.placeholder,e.getAttribute("aria-label"), ...Array.from(e.labels || [], l=>l.textContent)]
        .some(n => plain(n) === plain(field)));
    if (matches.length !== 1) throw Error("field");
    const e = matches[0];
    const info = [e.name,e.id,e.autocomplete,e.placeholder,e.getAttribute("aria-label"),e.labels?.[0]?.textContent].join(" ");
    if (/pass|code|pin|otp|login|account|card|credit|debit|payment|cvc|cvv|iban|secret|token|key|auth|captcha|social.security|bank|ssn|birth|e-?mail|phone|user.?name/i.test(info) ||
        e.closest("[inert],[hidden],[aria-hidden=true]") || getComputedStyle(e).visibility !== "visible") throw Error("unsafe");
    e.value = value;
    if (e.value !== value) throw Error("field");
    return "Field filled locally. Check it before submitting.";
  }
  function connect() {
    if (port || document.hidden || attempts++ >= 5) return;
    try {
      const current = browser.runtime.connectNative("blankHub");
      port = current;
      current.onDisconnect.addListener(() => {
        if (port === current) { last = ""; port = null; retry = setTimeout(connect, attempts * 700); }
      });
      current.onMessage.addListener(m => {
        if (typeof m.id !== "string" || m.page !== location.href) return;
        try {
          if (blocked()) return current.postMessage({id:m.id,error:"protected"});
          const value = m.op === "read" ? article() : m.op === "selection" ?
            selection() || (selectedPage === location.href && expires > Date.now() ? last : "") : m.op === "fill" ? fill(m.field,m.value) : "";
          current.postMessage({id:m.id, value});
        } catch { current.postMessage({id:m.id,error:"unavailable"}); }
      });
    } catch { retry = setTimeout(connect, 1000); }
  }
  document.addEventListener("visibilitychange", () => { if (!document.hidden) { attempts = 0; connect(); } });
  window.addEventListener("pageshow", connect);
  window.addEventListener("pagehide", () => { last = ""; clearTimeout(retry); const p=port; port=null; p?.disconnect(); });
  window.addEventListener("pointerdown", () => { if (!port) { attempts = 0; connect(); } }, {passive:true});
  connect();
})();
