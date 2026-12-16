# Direct UnifiedPush notifications

Captain qBit can receive encrypted Web Push notifications through a UnifiedPush
distributor installed on the same Android device. The sender delivers directly
to the distributor's push server. Captain qBit operates no relay.

## Set up a device

1. Install and configure a UnifiedPush distributor.
2. In **Settings → Notifications**, enable **UnifiedPush**. If your sender
   uses VAPID, enter its uncompressed P-256 public key in base64url format
   before choosing the distributor. Keep the signing key on the sender.
3. Allow Android notifications and wait for registration.
4. Choose **Copy Web Push subscription**. Transfer this JSON privately to your
   trusted sender. It contains an HTTPS endpoint and the Web Push keys
   `keys.p256dh` and `keys.auth`. Do not post it in logs or issues.
5. Send an encrypted test event. After verifying delivery, turn off any polling
   notifications you no longer need. The status notification and existing
   polling switches work independently of UnifiedPush.

The subscription is device-wide across configured qBittorrent servers in this
app installation. Registration alone does not configure qBittorrent or detect
server events. If the endpoint changes, copy the new subscription to the sender.
To change distributor or VAPID key, disable UnifiedPush and register again.
Remove obsolete subscriptions on the sender as well.

## Sender contract

Use a Web Push library that implements RFC 8291 (`aes128gcm`). Send a newly
encrypted UTF-8 JSON object for each event. Example payloads follow.

```json
{"type":"test"}
```

```json
{"type":"completed","name":"Example download"}
```

Supported types are `test`, `added`, `completed` and `checked`. The optional
`name` is limited to 512 UTF-16 code units. It is hidden when app lock is
enabled. Only these fields are accepted. Plaintext POSTs and ordinary ntfy
topic messages are ignored. Notifications open the app and follow the existing
alert sound and quiet hours settings. Push reception does not start polling.
