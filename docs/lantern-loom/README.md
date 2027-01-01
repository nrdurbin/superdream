# Lantern & Loom

Working title for an original monster-collecting RPG. This branch starts the Android game on the MIT-licensed parts of the superdream foundation. It is a spike, not a store build.

The app is a game that ships one bundled homebrew cartridge. It never imports or loads user-supplied ROMs.

## What this milestone contains

- `android/` — Kotlin + NDK host, classic 240×160 view, touch controls, audio, and a lantern flip stub.
- `docs/lantern-loom/` — this note.
- `THIRD_PARTY_NOTICES` — notices that travel with the Android work.
- Linux scripts that assemble `Sunseed.gba` with plain LLVM clang and run it headless in mGBA.

The bundled cartridge is now an original Lantern & Loom overworld slice: a lantern-lit village edge, one path screen, a walking player, a keeper with a text box, and a wandering Wisp. Sunseed remains in the tree as the MIT sample and clang proof, but the app boots only `LanternLoom.gba`.

## Licensing boundaries

Use only:

- MIT platform pieces, especially `ios/Platform/Core` (the C mGBA wrapper).
- MIT Grove/Sunseed sample sources and generated sample art.
- MIT pack format tools if a later milestone needs them.

Do not copy or ship:

- `ios/Packages/Emerald` (PolyForm Noncommercial)
- `ios/Import/GLB` and the PolyForm model tools
- `assets/Emerald` (CC BY-NC 4.0)
- superdream name, logo, or icon (`branding/`, `TRADEMARKS.md`)

Keep the MIT copyright notice: `Copyright (c) 2026 Anshu Chimala and the superdream contributors`.

Third-party emulator terms:

- mGBA 0.10.5 is MPL-2.0. Source: https://github.com/mgba-emu/mgba/tree/0.10.5
- This project applies `android/patches/mgba-0.10.5-shared-blip.patch` so the mGBA static library omits blip_buf and the app links `libblip_buf.so` instead. That patch is an mGBA build-file change and is offered under MPL-2.0 with the mGBA sources.
- blip_buf 1.1.0 is LGPL-2.1-or-later. The Android APK ships `libblip_buf.so` so a recipient can replace it. `android/tools/headless_relink.sh` rebuilds that library from the fetched sources.
- inih is BSD-3-Clause. The notice is in `notices/inih-BSD-3-Clause.txt`.

No Nintendo BIOS is shipped. mGBA's HLE BIOS is used.

## Layout

```
android/app/                 Android application
android/app/src/main/cpp/    JNI host, marker scan, GameDriver include
android/tools/               clang cartridge build, mGBA fetch, headless verify
android/patches/             mGBA CMake change for shared blip_buf
ios/Platform/Core/           MIT C wrapper reused by the Android host
ios/Packages/Grove/          MIT Sunseed sample
```

## Build from a clean Linux checkout

Prerequisites: Python 3, LLVM clang, CMake, Ninja, a C++ linker, JDK 17+, Android SDK 35, NDK 27.2.

```sh
export ANDROID_HOME="$HOME/android-sdk"   # or your SDK path
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"

# Original cartridge + headless mGBA proof
bash android/tools/verify_overworld.sh

# Debug APK (arm64-v8a)
cd android
./gradlew :app:assembleDebug
```

The debug APK is `android/app/build/outputs/apk/debug/app-debug.apk`.

`fixture.py` now prefers host `clang -target armv4t-none-eabi` and still falls back to `xcrun clang` on a Mac.

## Runtime spike

1. The host copies the bundled `LanternLoom.gba` into app storage and boots it through the MIT C wrapper. The phone stays in portrait: the 240×160 picture, or the lantern view, fills the top width, and the lower half holds a large d-pad and large A/B buttons.
2. Each frame the classic renderer uploads the 240×160 framebuffer with nearest-neighbor scaling.
3. Audio is drained from the wrapper at 48 kHz stereo.
4. On-screen pads send GBA key masks.
5. The native host scans the framebuffer for the player, keeper, and Wisp marker colors and exposes those positions to Kotlin.
6. The **Lantern** button swaps the classic picture for a simple 3D village/path stand-in driven by those markers.

## Stubbed on purpose

- Full RPG systems, battles, and finished art
- Saves UI, settings, gamepads, and a Play listing

## Next milestone

Play the portrait build on the Pixel, then extend the overworld loop: a second screen, a befriend interaction, and a first battle that still reads both views. Hold broad content production until that loop is comfortable on device.
