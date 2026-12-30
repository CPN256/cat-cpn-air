# CAT Phone

CAT Phone is the mobile-first PWA companion for the CAT project. It is kept separate from CAT Windows and CAT CPN AIR.

## Included now
- Mobile-friendly assistant interface
- Local memories with add/delete
- Simple task list
- Optional browser speech input and spoken replies where supported
- Offline app-shell caching
- Installable web-app manifest

## Current limitations
This is a starter build. General AI answers, online research, account sync, background wake-word listening, and control of other Android apps are not connected yet. Memories and tasks are stored in this browser on this device. Do not store passwords or sensitive information.

## Publish
The GitHub Actions workflow `.github/workflows/deploy-phone.yml` publishes the `phone/` folder to GitHub Pages when the branch is pushed. In repository Settings → Pages, ensure GitHub Actions is selected as the build and deployment source. The workflow requires Pages permission.

## Install on Android
After the Pages deployment succeeds, open the published CAT Phone URL in Chrome or Samsung Internet. Use the browser menu and choose Install app / Add to Home screen. The exact menu wording depends on the browser.
