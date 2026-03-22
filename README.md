# FocusLock – Android App
## Setup in Android Studio

### Requirements
- Android Studio Hedgehog or newer
- Android SDK 26+ (Android 8.0)
- Java 8

---

### Steps to Build & Run

1. **Open Project**
   - Open Android Studio → "Open an Existing Project"
   - Select the `FocusLock` folder

2. **Sync Gradle**
   - Click "Sync Now" when prompted

3. **Add ic_launcher icons**
   - Right-click `res` → New → Image Asset
   - Use any icon or the default launcher icon

4. **Build APK**
   - Build → Generate Signed Bundle/APK → APK
   - Or press Run ▶ to test on device/emulator

---

### First Launch – Grant Permissions

The app will ask for these (all required):

| Permission | Why |
|---|---|
| **Device Administrator** | Prevents uninstall during focus |
| **Accessibility Service** | Blocks non-whitelisted apps |
| **Battery Optimization** | Keeps timer running in background |
| **Display over other apps** | Shows lock screen on top |

---

### Features

#### ⏱ Fixed Duration Mode
- Set Years / Months / Days / Hours / Minutes
- Timer runs until that exact duration ends
- Survives reboots

#### 🔁 Recurring Schedule Mode
- Set daily start time (e.g. 06:00) and end time (e.g. 18:00)
- Set how long to keep the recurring schedule (e.g. 6 months)
- Focus is enforced every day within the window

#### 📱 Allowed Apps (max 5)
- Pick up to 5 apps that are accessible during focus
- All other apps are blocked by Accessibility Service

#### 🔒 Lock Mechanisms
- Device Admin → blocks uninstall
- Accessibility Service → blocks Settings/other apps
- Back button disabled on lock screen
- Foreground service with WakeLock keeps timer alive
- Session restored after device reboot

#### 🆘 Emergency Exit
- **Long press** the Emergency Exit button for 10 seconds
- **Password** (if set) – click the button and enter the password

---

### Architecture

```
TimerManager.java           – Shared state in SharedPreferences
MainActivity.java           – Setup screen (timer + app picker)
AppPickerActivity.java      – Scrollable app list, max 5 selected
AppPickerAdapter.java       – RecyclerView adapter
FocusLockActivity.java      – The lock screen shown during session
FocusForegroundService.java – Background timer + notifications
FocusAccessibilityService   – Monitors foreground app, blocks others
DeviceAdminReceiver.java    – Prevents uninstall during session
BootReceiver.java           – Restores session after reboot
```
