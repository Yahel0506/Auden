# auden-feedback

A Cloudflare Worker that takes the app's "Send feedback" report (description, tags, images, a video, logs, device data) and
posts it to the private `#📥-feedback` channel through a Discord webhook. The webhook is a secret of the Worker and
never reaches the APK.

```bash
cd web/feedback && npm install
npx wrangler deploy
npx wrangler secret put DISCORD_WEBHOOK      # Discord: channel settings, Integrations, Webhooks
npx wrangler secret put FEEDBACK_APP_SECRET  # the same value as in local.properties
```

The app signs with `FEEDBACK_APP_SECRET` (`local.properties`, the environment, or the repository secret of that name in
CI); a build without it offers no feedback. `FEEDBACK_URL` overrides the Worker's address for a staging deployment.
Requests are limited to 4 a minute for each IP and 9.5 MB.
