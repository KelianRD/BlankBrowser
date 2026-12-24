# Floating AI Hub

## Getting started

On a browser tab, tap the round Blank mark to open the four tools. Drag
to move it and release to snap to an edge. Long-press to hide it only
on the selected tab. To bring it back, choose **Settings → AI Hub →
Restore bubble on this tab**. The global switch and per-tool switches
take effect on **Save settings**. The bubble yields to fullscreen content
and browser search. Its relative position is shared between tabs.

Use the minus button or Android Back to minimize a tool. Tap the bubble
to resume it. The chevron changes panel height and the cross closes the
panel and stops active work. A minimized request can keep running.
Closing a tab discards its in-memory workspace. Page navigation invalidates
the pending request review, page context, current summary and translations.

## Local and external processing

**On device** is the default. It finds passages and produces ranked extracts
in the source language. It does not contain a generative model. For generative
answers, explanations, rewritten summaries, selected-text translation and
optional agent analysis, open **Settings → AI Hub** or the panel gear.

1. Choose OpenAI, Mistral, Groq or Custom. Verify the model ID with your
   provider. Custom takes a full HTTPS chat completions URL without credentials,
   query or fragment. An HTTPS server you operate can also serve a local model.
2. Enter a key issued by that provider and save. Only Custom permits a server
   without authentication. The endpoint must support OpenAI-compatible chat
   messages and streamed server-sent events. API access and billing are
   independent of any chat subscription.
3. Before sending, review the destination and editable text. Remove private
   material. **Cancel** sends nothing. The provider receives the reviewed
   request with a fixed reading instruction, model ID and its own credential.
   The provider's logging, billing and retention rules apply. Errors and rate
   limits require manual retry. A stopped request cannot retract data already sent.

Browser cookies and stored passwords are not request inputs. The bridge
only reads the top frame, skips form controls and rejects detected sign-in,
payment and challenge pages. The native reader can serve as a text fallback.
Pattern-based filtering cannot recognize every secret, personal detail or
malicious instruction. Only send material you are authorized to share.
Do not use the Hub on confidential documents or account pages. Provider
responses cannot execute commands. Keys are encrypted with Android Keystore
and tied to the endpoint. **Remove API keys** deletes saved provider keys.

## Tools

### AI Sidebar Assistant

Enable **Include current page and recent chat** to add the extracted page
and up to five recent exchanges. Leave it off for a standalone question.
Selection actions request the selected text separately. Select text on the
page just before opening the panel. The page script keeps a short-lived
selection for up to 45 seconds. Restricted pages and frames can prevent
selection access. Copy, regenerate, stop, or start a new conversation in
the panel. Rendering supports basic Markdown, headings and fenced code.

### Website and PDF Summarization

Choose a format and language, then summarize or ask a follow-up. Outputs
can be copied, shared and saved. Check section numbers and PDF page labels
against the source. Website sections are generated from available headings
or reader paragraphs. Large sources can be sampled. The context limit is
measured in characters. Generated citations and conclusions can be wrong.

Text PDFs require Android 15 or newer and an open PDF accessible through
Gecko. Reading uses a memory-backed file and Android PdfRenderer on a worker.
Limits include 32 MB, 200 pages, 12,000 characters per page and roughly
200,000 extracted characters. Some protected PDFs, images and scanned pages
have no usable text. This build has no OCR engine. It does not upload files
for conversion. Missing text on mixed documents can make a summary partial.

### AI Browser Agent

Enable only the needed permissions in settings. Write up to six supported
steps separated by **then** or a newline. Review the plan and approve each
step individually. Pause blocks the next step. Stop cancels outstanding
work where possible. It cannot undo completed changes or navigation.

- **Research solar panels then find prices** uses your configured search
  engine in the current tab and searches the loaded page.
- **Open https://example.org then extract data** navigates and returns
  section text as JSON. Only simple HTTPS addresses are accepted.
- **Compare tabs 1 and 2** gathers passages from two loaded tabs in the same
  browsing mode. Review the numbered list before approving. You can request
  a separate provider analysis of local results.
- **Group tabs as Reading** groups ungrouped tabs in the current mode.
  **Switch to tab 2** can be used as the last step.
- **Fill "City" with "Paris"** only sets one eligible empty text input on
  HTTPS. A site can read the field immediately. Framework-controlled forms
  may revert the value. Always check the result yourself.

The planner uses a fixed local command vocabulary. Neither page text nor
model output becomes a plan. The agent has no generic click, script, payment,
login, CAPTCHA, delete, message-send or submit action. Complete sensitive
steps yourself. Navigation and searches contact websites even in local mode.

### Real-Time Translation

Select source and target or let Gecko detect the source language. **Translate
page** and **Original** use the existing Gecko translation engine. Supported
language pairs, model downloads, layout fidelity and updates to dynamic
content depend on Gecko and the site. Automatic translation rules are for
normal browsing. Site rules override language rules. Use **Get selection**
or paste text for reviewed provider translation. The last eight selection
results can be reused on the same page.

## Storage

Chats live in the tab by default. Optional encrypted history stores up to
16 recent turns per normal tab for that tab ID. **Save** stores up to 20
summaries in an encrypted library shared by normal tabs. Private tabs never
save chats or summaries, do not persist language rules and block external
AI by default. If enabled for private browsing, external requests still
require individual review. Copy and share actions leave the browser.
**Clear Hub data** removes saved chats, summaries, automatic site and language
rules and in-memory Hub work across tabs. Remove keys separately.
