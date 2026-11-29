# applock

An app lock for Android. It asks for a fingerprint or a password before a chosen app opens. It is meant for a Samsung Galaxy A32.

This is an early version. It builds, but it has not been fully tested on a phone.

## what it does

| feature | notes |
|---|---|
| lock apps | any app with an icon, including phone and contacts |
| unlock | fingerprint or password |
| unlock timer | every time, 15 seconds to 30 minutes, custom, or screen off |
| pause | one switch turns protection off and on |
| search | find an app by name |
| lock now | locks everything again at once |
| failed attempts | time and app of wrong tries, kept on the phone |
| change password | password or PIN |
| theme | light blue, follows dark mode |
| detection | accessibility or usage access |
| calls | a ringing or active call is not blocked |
| block uninstall | optional, uses device admin |
| recent apps lock | experimental |
| internet | the app has no internet permission |

## docs

- [install and setup](docs/install.md)
- [how it works](docs/how-it-works.md)
- [testing and recovery](docs/testing.md)

## limits

- safe mode or adb can get around the lock
- a locked app can show for a moment before the lock appears
- notifications of locked apps are not hidden
- any fingerprint saved on the phone can unlock
- split screen and pop-up windows may not be covered
