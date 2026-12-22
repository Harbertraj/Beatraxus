# BeatRaxus secure patch uploader setup

The GitHub token belongs only in Cloudflare Worker secrets. Do not put it in the HTML page, repository, or a screenshot.

## 1. Enable GitHub Pages

In repository Settings → Pages:
- Source: Deploy from a branch
- Branch: main
- Folder: /docs
- Save

The page will be published at:
https://harbertraj.github.io/Beatraxus/patch-upload.html

## 2. Create a fine-grained GitHub token

Create a fine-grained personal access token restricted to the `Harbertraj/Beatraxus` repository. Grant **Contents: Read and write** only. Give it an expiry date. Do not grant Administration or workflow permissions.

## 3. Deploy the Cloudflare Worker

Install Node.js and Wrangler, then from the repository root:

```sh
cd cloudflare
npx wrangler login
npx wrangler deploy
```

Copy the deployed Worker URL printed by Wrangler (usually ends in `.workers.dev`).

## 4. Add backend secrets

From the `cloudflare` directory:

```sh
npx wrangler secret put GITHUB_TOKEN
```

Paste the fine-grained GitHub token when prompted.

Create a long random uploader passcode (at least 32 random characters), then set it:

```sh
npx wrangler secret put UPLOAD_PASSWORD
```

Paste the passcode when prompted. Keep it private. The upload page remembers this passcode in this browser after the first successful upload; it never receives the GitHub token.

## 5. Connect the page to the Worker

Edit `docs/patch-upload.html` and replace:

```js
const UPLOAD_ENDPOINT="REPLACE_WITH_CLOUDFLARE_WORKER_URL";
```

with the exact deployed Worker URL, for example:

```js
const UPLOAD_ENDPOINT="https://beatraxus-patch-uploader.<your-subdomain>.workers.dev";
```

Commit and push that one-line change to main. Wait for GitHub Pages to deploy.

## 6. Use it

Open the Pages URL, enter the uploader passcode once, choose a `.patch` file and tap **Upload patch and start**. The page remembers the passcode on that browser. GitHub Actions validates and applies the patch, then commits the resulting changes to main and removes the temporary patch file.

To stop remembering the passcode on a device, tap **Forget saved passcode**. To revoke backend access, rotate or delete the Cloudflare `UPLOAD_PASSWORD` secret. Revoke the GitHub token separately if it is no longer needed.

## Important

- The GitHub token is stored only as a Cloudflare Worker secret.
- The browser stores the uploader passcode in local storage. Anyone with access to the unlocked browser profile could use it; clear it on shared devices.
- Uploads are limited to 5 MB and accepted only from the BeatRaxus GitHub Pages origin.
- The workflow has not yet been tested with a real patch.