# testing and recovery

## checks

| check | expected |
|---|---|
| fingerprint and password | both unlock |
| back on the lock screen | goes home |
| unlock timer | asks again only after the chosen time |
| screen off then on | asks again |
| protection switch off | apps open without asking |
| lock now | locked apps ask again |
| wrong password | shows in failed attempts |
| restart the phone | lock still works |
| incoming call with phone locked | can be answered |
| open recent apps with that option on | asks first |

## recovery

If you forget the password or the app misbehaves, restart in safe mode (hold power off in the power menu). Then turn off App Lock in device admin apps and uninstall it.
