---
kind: guide
---

# Specs

A spec says what a feature is for and how we'll know it's done, for both users of Teleport: me on
the phone, and the agent at the CLI. It's the authority for intent. `/spec` writes them from
[`_template.md`](_template.md).

- **One feature per spec,** named for the feature.
- **Reasons in the human's words.** An inferred reason ends in *(inferred)*.
- **"Done when"** says what must be proven, not which tests prove it.
- **Status:** `proposed` → `building` → `shipped` or `dropped`. When intent changes, edit the spec
  first, then the code.

| Spec | Status |
| --- | --- |
| [Push a build to the phone](push-to-phone.md) | proposed (the Tailscale shape; the plans still describe the VPS relay) |
| [Installing a build](installing.md) | building |
| [Cellular data budget](cellular-budget.md) | building |
