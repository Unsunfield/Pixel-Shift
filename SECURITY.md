# Security Policy

## Supported Versions

Security updates are provided for the latest released version of **Pixel Shift**.

| Version | Supported |
| --- | --- |
| `1.0.1` | :white_check_mark: |
| `< 1.0.1` | :x: |

## Reporting a Vulnerability

Please **do not** open a public GitHub issue for security vulnerabilities.

Instead, report vulnerabilities privately through [GitHub Security Advisories](https://github.com/Unsunfield/Pixel-Shift/security/advisories/new) and include:

- The affected app version, Android OS version, and device model
- Clear steps to reproduce the issue (or a minimal proof of concept)
- A description of the potential security impact

### What to Expect

- **Initial acknowledgement:** Within **72 hours**
- **Triage & status update:** Within **7 days** (whether the report is accepted, needs more information, or is declined)
- **Fix & disclosure:** Accepted vulnerabilities are patched in a new release, and public disclosure is coordinated after the fix is available

## Scope & Privacy Notes

Pixel Shift processes all multi-frame images **locally on-device**, saves output files only to the user's `Pictures/PixelShift` MediaStore collection, and does not upload photos to external servers.

In-scope security areas include:

- Camera and storage permission handling
- MediaStore and `Intent`/URI access handling
- APK signature / integrity verification (`SecurityManager`)
- Native C++ / JNI code (`app/src/main/cpp`)
- Vulnerabilities in third-party dependencies
