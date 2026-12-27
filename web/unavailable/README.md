# The notice in Auden Web's place

While the web player is not available, the Pages project `auden` serves this folder instead of `app/dist`: one static page that sends people to Auden Desktop. Nothing else of the player reaches the browser.

```bash
cd web/unavailable && ../connect/node_modules/.bin/wrangler pages deploy . --project-name auden --branch main
```

Deploy from inside this folder, so `web/functions` is left out. To bring the player back, deploy `app/dist` from `web/` as in [the web README](../README.md).
