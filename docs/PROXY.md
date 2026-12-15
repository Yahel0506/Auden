# Proxy support

Auden can send its HTTP and HTTPS traffic through an HTTP or SOCKS5 proxy.
The global setting and per-source overrides are available under **Settings →
Sources**. Each user-added addon or module has its own route menu.

Production phone builds accept plain HTTP addon addresses on loopback, private
networks, and `.local` hosts. Public addon addresses require HTTPS, including
when routed through a proxy. The same address policy applies to WebDAV and
Resonance servers. Dev builds also allow public HTTP addresses.

## What is routed

The app routes HTTP requests through the shared OkHttp transport. Source requests
use the source's route for the configured host and any learned stream or module
API hosts:

- addon manifest, search, metadata and stream requests;
- module index and JS downloads, plus the API and CDN hosts those modules
  fetch from inside their sandbox;
- YouTube Music / InnerTube metadata and stream resolution;
- JioSaavn;
- audio streaming and downloads (ExoPlayer's `OkHttpDataSource`);
- artwork (Coil);
- lyrics providers, scrobbling, party sync and Discord REST/gateway calls.

When the proxy is disabled, the selector answers `Proxy.NO_PROXY` and the app
connects directly exactly as before.

## Protocols

| Setting | Behaviour |
| --- | --- |
| **HTTP** | Sends HTTP requests to the proxy and opens HTTPS destinations with `CONNECT`. This is the usual choice for a Squid, Privoxy, mitmproxy or home-router proxy. |
| **HTTPS** | Kept as a distinct choice, but Android's network stack cannot open a TLS connection *to the proxy itself*. OkHttp therefore treats it as an HTTP proxy; HTTPS destinations still work through `CONNECT`. Use **HTTP** unless you know your proxy expects a plaintext proxy connection. |
| **SOCKS5** | Uses a SOCKS5 proxy for both HTTP and HTTPS. Username/password authentication is supported. |

HTTP proxy authentication uses the standard `Proxy-Authorization: Basic`
challenge/response. SOCKS5 authentication is performed by the JDK's SOCKS
socket implementation.

## Per-source overrides

A user-added addon or module source can choose:

- **Use app proxy** — follow the global setting (default);
- **Direct connection** — always bypass the proxy, even when the global proxy is
  on;
- **Custom proxy** — use a different endpoint and credentials for this source.

The addon's own host is registered when the source list changes. When the addon
resolves a stream URL, that host is registered too, so the audio fetch follows
the same decision as the request that produced it. A module's index, JavaScript
downloads, and `fetch()` calls run with the source's route in scope, so redirects
do not fall back to the global setting mid-call. Only returned stream hosts are
registered for later unscoped media requests. Addon redirects are followed
manually, with the same source scope applied to each request.

A host no source has claimed still follows the global setting. Requests the
addon server makes itself to a music service happen on that server and are
outside the app's control.

Built-in sources (YouTube Music and JioSaavn) follow the global setting. The
per-source override is for user-added sources.

## Failure behaviour

A configured proxy is never silently bypassed:

- An enabled global proxy with a missing or invalid host/port makes requests fail
  instead of connecting directly.
- A **Custom** route whose endpoint is disabled or invalid also fails closed.
- A proxy that is down, rejects the credentials, or cannot reach the destination
  surfaces as a normal network error. **Test connection** reports whether the
  proxy was reached and distinguishes a rejected login from an unreachable
  endpoint.

Changing the global proxy or a source's route evicts pooled connections, so a
keep-alive socket opened through the old route cannot carry the next request
around the new one.

## Credentials

The global password is stored in the app's encrypted credential store
(`AuthStore`), not in plain-text preferences. A per-source password is stored in
the encrypted source configuration file. Both `ProxyConfig` and `SourceProxy`
redact credentials from `toString()` so an accidental log line cannot leak them.

## Limitations

- **Remote addon servers.** The Android app can proxy its request *to* the addon
  server and the audio URL *from* it. Requests the addon server makes to a music
  service happen on that server and are outside this app's control.
- **TLS to the proxy.** Not supported by Android/OkHttp. See the protocol table.
- **WebView traffic.** Google sign-in, Spotify authorization and the YouTube
  PoToken WebView use Android's WebView network stack, which follows the
  platform proxy rather than this app setting.
- **No PAC or bypass list.** Every HTTP/HTTPS host follows the global setting
  unless a registered source route says otherwise.
- **DNS.** The proxy hostname is resolved on the device. Destination resolution
  is left to the proxy where the protocol allows it (HTTP proxies always
  resolve the destination; SOCKS5 may receive a hostname), so a proxy can reach
  a service that the device's own DNS cannot. Sandboxed modules still check
  the destination with the device's DNS before sending the request through a
  proxy, then the proxy resolves the destination for the connection.
- **Shared addon hosts.** Routing is selected by hostname. If multiple user
  sources use the same host with different overrides, the last route published
  for that host applies to both.
- **SOCKS5 credentials.** The JDK provides SOCKS authentication through a
  process-wide authenticator. Credentials are sent only when the proxy host and
  port match a configured SOCKS endpoint. If two configured endpoints share a
  host and port but use different credentials, the endpoint cannot identify
  which login it expects.

## Testing

The proxy model, routing table and tester have JVM tests under
`shared/src/jvmTest/kotlin/com/music/bitchord/data/proxy/`. They cover:

- hostname and port validation, including IPv4 and IPv6 literals;
- global, inherit, direct and custom routing;
- stream-host registration and case-insensitive host matching;
- fail-closed invalid endpoints;
- HTTP proxy authentication, including per-source credentials at a shared
  endpoint;
- SOCKS5 with and without username/password;
- a rejected login, an unavailable proxy and a direct connection.
