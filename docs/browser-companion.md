# Using the iPad web dashboard with Companion 0.10.0

The Vercel site offers a launcher in Settings → Connection. Enter the private IPv4 address displayed by Companion. Safari opens the dashboard served by JXL on port 8444. Bookmark that local address for everyday use. The hotspot must allow traffic between its clients. Media audio continues over the selected audio route independently of the Wi-Fi connection.

## Initial provisioning while parked

1. Update the existing Companion with the signed APK for its installed package and signing identity. Update the static site from apps/web-console to make the launcher available. Direct access to the local dashboard works independently of the public site.
2. In Companion's Pairing screen, export the public JXL certificate and transfer it to your Mac through a trusted channel. Compare its SHA-256 with the identity previously verified on the JXL.
3. From the repository root, run the following in zsh. Use a new output directory and the current private IPv4 address.

   ```sh
   read -r 'jxl_ip?Current JXL hotspot IPv4 address: '
   python3 tools/issue-browser-cert.py "$HOME/Downloads/jxl-identity.cer" "$jxl_ip" "$HOME/Downloads/jxl-browser-trust" --openssl /opt/homebrew/opt/openssl@3/bin/openssl
   ```

4. Transfer **jxl-web.cer** back to JXL. Select **Import browser server certificate** in Pairing, with the same private interface selected. Stop and start Companion once to apply it. Check browser listener status. The separate native listener retains its existing certificate.
5. Transfer **ipad-trust.cer** directly to the iPad through a trusted channel. Verify the certificate against the Mac's printed SHA-256 before trusting it. Install the certificate profile. On iOS 10.3, enable full trust for that root under Settings → General → About → Certificate Trust Settings. A certificate warning when opening the dashboard means setup is incomplete.
6. Open the local HTTPS URL printed by the tool in regular Safari. Generate an enrollment code on Companion, enter it in the local dashboard and confirm while parked. Companion supports one trusted controller. Switching from an enrolled Android controller requires deliberately stopping the service and revoking the old pairing before enrolling Safari. Decide whether to switch before revoking. Bluetooth audio pairing is separate.
7. Reopen the bookmarked local page on the same hotspot. Safari uses its secure persistent cookie to obtain a new session. Clearing website data or switching browser storage contexts can require enrollment again.

## Operation and qualification

The local dashboard polls authenticated state every three seconds while visible. Check the JXL reading against the stock display while parked. Disconnect Wi-Fi and verify that the reading disappears, then reconnect and verify fresh state returns. Repeat after Safari and Companion restart. Check that the exported certificate selector, TLS handshake, cookie persistence and hotspot peer connectivity work on the actual head unit and iPad 4.

The footer distinguishes browser playback volume from reported JXL volume. Hardware commands depend on the capabilities and permissions returned by Companion. Qualified parked trials require operator confirmation, current state and the existing server-side restrictions. Restore the baseline after an approved trial. Physical JXL EQ and speaker-zone writes remain unavailable. Browser audio processing applies to the local player, and Companion simulator controls affect simulated settings only.

The server certificate is issued for a specific private IP and is valid for 365 days. Reserve a stable address if the hotspot supports it. Address change or expiry requires certificate reprovisioning. This workflow creates a temporary signing key on the Mac and discards it after issuance. Remove the old trust profile when retiring or replacing the certificate authority. Unattended recovery after an address change remains a zero-touch release gap.

With Companion 0.10.1, open the local dashboard and select **Scan Companion QR photo**. Take a close-up of the same enrollment QR displayed for the mobile app or select a saved photo. Safari sends a resized grayscale image only to the local HTTPS listener. Companion checks the QR against its own endpoint, identity, expiry and active enrollment code. Select **Pair while parked** to enroll. Camera capture depends on the browser's image picker. Manual code entry is always available. Both methods require the initial browser certificate setup above.

From Companion 0.10.4, manual browser enrollment uses the six-digit **Browser pairing code**. Enter all six digits, including leading zeros. The five-minute enrollment window opens only after parked confirmation. Five wrong guesses lock manual entry globally until another code is generated locally. QR enrollment retains its separate full-length random token. Successful enrollment closes both paths. Older mobile clients can use the QR or **Copy token for mobile manual setup**.

### Responsive browser dashboard

Open `apps/web-console/index.html` for standalone use, or use the copy bundled in Companion after an approved deployment. Home uses a bottom dock on narrow upright displays and a side rail in landscape. In the parked layout editor, expand one pane or restore the saved split. Arrow keys move focus between navigation links; Enter opens the focused page.

In the native app's journey history, select a recording and choose **Copy recording JSON**. On the browser's Vehicle page, paste it under **Import a recording**. Select a sensor and drag the graph or step through individual samples with the slider. The time axis uses elapsed time, and missing values, transport changes and intervals longer than 15 seconds break the trace. Imports stay in memory until closed or the page is reloaded. The export identifies the recorded transport but does not establish the origin of the data. Live OBD and the Garage ledger remain native-app features.

Media’s five-band gain plot follows the settings applied to the chosen local audio file. Car sound shows the capabilities reported by the connected Companion. To check layouts on a development machine, run `node tests/web-console/responsive.cjs`; set `CHROME_BIN` if Chrome is installed outside the default macOS location.
