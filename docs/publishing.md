# Publishing to the JetBrains Marketplace

Reference: <https://plugins.jetbrains.com/docs/intellij/publishing-plugin.html>.
The plugin is named **Code Tour Studio** and its ID is **`dev.codetour`**. The ID can never change after the first
public release; the display name can.

Everything below that involves your account, keys or secrets is done by hand: none of it belongs in the repository.

## 1. Sign the plugin (once)

Run this in a terminal, in a folder **outside the repository** (for example `~/.codetour-signing`):

```sh
openssl genpkey -aes-256-cbc -algorithm RSA -out private_encrypted.pem -pkeyopt rsa_keygen_bits:4096
openssl rsa -in private_encrypted.pem -out private.pem
openssl req -key private.pem -new -x509 -days 365 -out chain.crt
```

The first command asks you to choose a passphrase, the second asks for it again, the third asks a few questions
about the certificate owner (any sensible values).

`private.pem` is the **decrypted** key: anyone holding it can sign as you. Keep all three files in a password
manager and never paste them anywhere. The certificate expires after 365 days.

## 2. Add the secrets to GitHub

With the [GitHub CLI](https://cli.github.com/) (`gh auth login` once), from the folder holding the files.
Multi-line values are Base64-encoded:

```sh
base64 -i chain.crt   | tr -d '\n' | gh secret set CERTIFICATE_CHAIN -R qwackididuck/code-tour-intellij
base64 -i private.pem | tr -d '\n' | gh secret set PRIVATE_KEY       -R qwackididuck/code-tour-intellij
```

| Secret | Content |
|---|---|
| `CERTIFICATE_CHAIN` | Base64 of `chain.crt` |
| `PRIVATE_KEY` | Base64 of `private.pem` (the decrypted key) |
| `PRIVATE_KEY_PASSWORD` | Not needed with the decrypted key above. Only set it if you sign with the encrypted key instead |
| `PUBLISH_TOKEN` | Marketplace token, see step 4. Add it only after the first upload |

Without the signing secrets the release workflow still works and ships an unsigned zip.

## 3. First upload (manual)

Gradle cannot create a plugin, only update one.

1. Create a JetBrains Account and sign in to the Marketplace.
2. Build the signed zip locally with the three signing variables exported, then
   `./gradlew signPlugin`, or take the `*-signed.zip` attached to a GitHub release.
3. Profile, **Add new plugin**: upload the zip and fill in the listing.

Before uploading, have these ready: at least one **tag**, **screenshots** (1200 x 760 minimum, default IDE theme,
no personal data), and the source and issue tracker links. The text of the listing comes from `plugin.xml`.

## 4. Automatic publishing

Once the first version has been approved, create a token under your profile, My Tokens, and add it as the
`PUBLISH_TOKEN` secret. From then on every release created by the Release workflow is also signed and published
(`./gradlew publishPlugin`). Marketplace rejects duplicate versions, which the automatic versioning prevents.

## Checks

`task verify` runs the Plugin Verifier against the recommended IDEs (downloads about 1 GB the first time).
`MarketplaceReadinessTest` encodes the listing rules for the plugin ID, name, vendor, description, change notes
and logo.
