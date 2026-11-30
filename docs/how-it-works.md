# how it works

An accessibility service gets an event when the window changes. To know when recent apps is open it looks for the Close all button on the home screen app. It does not look at the content of other apps, and nothing is saved or sent. If the new app is in the locked list, a lock screen opens on top of it.

Each app is unlocked separately. The time you left an app is kept in memory and compared with the unlock timer. Turning the screen off locks everything again.

The password is not saved as text. It is saved as a salted PBKDF2-HMAC-SHA256 hash with 210000 rounds. After 5 wrong tries there is a 30 second wait.

There is a second method that uses usage access instead. It also needs permission to display over other apps, shows a notification while running, is a little slower and cannot lock recent apps.

Android does not let one app hide the preview of another app. The recent apps lock only asks before the recent apps screen is shown, so a preview can still flash.

| file | job |
|---|---|
| LockEngine.java | decides when to lock |
| LockService.java | accessibility method |
| MonitorService.java | usage access method |
| LockActivity.java | the lock screen |
| MainActivity.java | settings and app list |
| Store.java | settings and password hash |
