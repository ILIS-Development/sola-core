# Origins

Code is copied into this repository in steps. Each step adds a row here, with the exact commit it was copied from, so that history can be followed back.
The full history stays in the source repositories.

| Part here | Copied from | Commit | Date |
|---|---|---|---|
| `core`: shared utilities | `ILIS-Development/sl-common` | `87e71b9e75` | 2026-12-27 |
| `core`: messages | `ILIS-Development/sl-messaging` | `f14e8272c1` | 2026-12-27 |
| `core`: server code and foundation | `ILIS-Development/sl-services` | `d91fba25f1` | 2026-12-27 |
| `core`: document storage (`digitalarchive`) | `ILIS-Development/sl-services` | `d91fba25f1` | 2026-12-27 |

Left out for now, to be brought in when needed: the shared scan folder and its previews (part of `digitalarchive`), scheduled emails (`scheduler`) and file handling (`FileUtility`, `NetworkFolder`).
Left out for good: Drools rules (`rules`; nothing else uses it), SOAP and transfer classes (`contracts`, `webservices`), desktop helpers (`WindowUtility`) and
`DateUtility` (contains Sun code under the LGPL; replaced by a new class).

## Planned sources
| Source | Origin at FAO | Used for |
|---|---|---|
| `ILIS-Development/reg-*` | `SOLA-FAO` | Registry: reference behaviour |
| `ILIS-Development/sl-*` | `SOLA-SL-FAO` | State Land: additional functions |
| `ILIS-Development/cs-*` | `OpenTenure` | Community Server: pattern for the move to current Java |
| `ILIS-Development/wa-*` | `SOLA-WA-FAO` | Web Admin |
