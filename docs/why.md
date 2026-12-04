---
kind: guide
---

# Why Teleport exists

Read this when a choice feels like it's drifting. The first-person text is from the design written
with the human on 21 Oct 2026. It is their intent, not word-for-word quotes.

## The problem

I work with an AI coding agent on Android apps. I want to be away from my desk (walking the dog,
say), tell the agent to change something, and when it finishes, have the new build land on my phone
with a notification: "New build ready: <summary>. Install?" Then I test it and tell the agent what
to do next.

The loop I'm optimising is **agent finishes → APK on my phone → I'm using it**, with as few taps and
as little setup per project as possible.

## What I asked for

- **No Google, Firebase or Cloudflare.** One fixed-price VPS only, and nothing hosted or metered that
  could bill unexpectedly.
- **Send only what changed.** Debug APKs are about 300 MB, so transfers are delta, with a full
  download as the fallback.
- **Download automatically, install only on my tap.**
- **A cellular budget.** 700 MB a day of Teleport downloads on metered networks. Beyond that, ask
  me; each allow adds 700 MB.

## Who it's for

Me, and one phone: a Google Pixel 9 Pro XL on stock Android (I said "Pixel 9 XL"; the Pro XL is
assumed). The agent and the `teleport` CLI run on my SteamOS dev machine.
