# Initial UI and map appearance

Author: 寒叙 (@Hanxu4131).

The local BYD Carplay implementation was tested on a 2023 BYD Tang DM-i Champion Edition, platform/controller 21. The owner confirmed that ordinary CarPlay followed light/dark head-unit changes after these initial display declarations were added. This is the source implementation's vehicle result, not a vehicle test of this upstream port, and is not a claim of CarPlay Ultra support.

Both main and alternate displays declare UI and map appearance in `/info`, before the existing runtime `setNightMode` commands. The upstream theme selection, sensors and configuration-change handling remain unchanged. No reconnect, Wi-Fi configuration, vehicle identifiers or extra polling are introduced.

| Field | Value |
| --- | --- |
| `uiAppearanceMode`, `mapAppearanceMode` | the mode DiPlay applies when the iPhone asks: `0` day, `1` night |
| `uiAppearanceSetting`, `mapAppearanceSetting` | `0`, automatic: the iPhone follows later `setNightMode` commands |

The four fields describe the initial UI/map mode; they are not a substitute for runtime theme updates or evidence that an iPhone acknowledged a particular command. Existing day/night controls still choose the desired runtime mode. The protocol test covers both displays. This upstream integration needs an in-car test of initial connection and live light/dark switching, including forced modes and the instrument display.

## Why the mode follows DiPlay

Until 2026-12-15 DiPlay always declared mode `0`, read as "automatic". On an iPhone with iOS 27.0.1 and CarPlay's own appearance set to Always Dark, `0` means day. The iPhone picks the wallpaper once, while CarPlay starts, and the first `setNightMode` reaches it at about the same time. Most likely the command sometimes comes too late: the wallpaper then kept its day look for the whole session; sometimes it was the light variant behind an otherwise dark CarPlay. Sending `setNightMode` again at the first frame and 2 s later did not change it.

Measured on a spare phone (Android 10, wireless, DiPlay on Always night) by reconnecting and reading the wallpaper's brightness:

| Declared mode | `setNightMode` | Sessions | Wallpaper in its day look |
| --- | --- | --- | --- |
| `0` | held back | 3 | 3 |
| no appearance fields | held back | 3 | 3 |
| `1` | held back | 3 | 0 |
| `0` | sent (three times in 36 of them) | 70 | 20, of which 4 used the light variant |
| `1` | sent | 37 | 0 |

Leaving the fields out, as 0.2.15 did, therefore starts in day mode too.

Not measured: switching between day and night during a session that started with mode `1`, with CarPlay's own appearance on Automatic; a car; the instrument display.
