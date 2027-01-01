# Lantern & Loom test signing

Debug and release APKs from this project are signed with one persistent test key so a newer build installs as an update over the previous one. The first APK signed with this key will not install over an older debug-key build. Uninstall that older app once, then later builds update in place.

## Where the key lives

The keystore and its passwords are **not** in git. On the machine that produced the current test builds they are stored at:

```
/cursor/stores/self/artifacts/lantern-loom-signing/lantern-loom-test.jks
/cursor/stores/self/artifacts/lantern-loom-signing/credentials.properties
```

`credentials.properties` holds `storePassword`, `keyAlias`, and `keyPassword`. Do not commit either file.

## Gradle

Gradle reads the key from environment variables, or from `android/local.properties` when a variable is unset:

| Environment | local.properties |
| --- | --- |
| `LANTERN_STORE_FILE` | `lantern.storeFile` |
| `LANTERN_STORE_PASSWORD` | `lantern.storePassword` |
| `LANTERN_KEY_ALIAS` | `lantern.keyAlias` |
| `LANTERN_KEY_PASSWORD` | `lantern.keyPassword` |

`android/local.properties` is gitignored. A build fails if the keystore path or passwords are missing, so a debug APK is not silently signed with a one-off debug key.

## Versions

`versionCode` is the git commit count of `HEAD`. `versionName` is `0.1.<commit count>` and is shown in Menu.
