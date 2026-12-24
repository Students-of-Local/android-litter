# Litter for Android

The phone app of [Local Studio](https://github.com/Students-of-Local/local-studio), for Android. The iPhone and iPad app is [ios-litter](https://github.com/Students-of-Local/ios-litter).

Pair it with your computer once. Then every thread on that computer is on your phone, live: read along, answer, steer or stop a run, start a new thread, review the changes, commit and push.

## Pair

1. In Local Studio, open **Settings › Phone**, turn on **Remote access** and choose **Pair a Phone**.
2. Scan the code with Litter. A code works once, for ten minutes.

## How it connects

Litter talks straight to your computer. There is no account and no server of ours in between.

| Route | What you need |
| --- | --- |
| Same network | Nothing |
| [Tailscale](https://tailscale.com) | Tailscale on both devices |
| [Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/) | Your own tunnel to `http://localhost:18092`, its address entered in Settings › Phone |

Litter tries your routes and keeps the best one that answers. Everything is encrypted between the phone and your computer with keys only those two have, so a tunnel in between cannot read it.

A message you write without a connection is kept and sent when the connection is back. Threads you opened before can be read offline.

Notifications arrive while Litter is open or was just closed. There is no push service.

## Build

See [AGENTS.md](AGENTS.md).

## License

GNU General Public License version 3, with an additional permission under section 7 for distribution through the Apple App Store and Google Play. See [LICENSE](LICENSE).
