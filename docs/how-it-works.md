# how it works

An accessibility service gets an event when the window changes. It does not read screen content. If the new app is in the locked list, a lock screen opens on top of it.

Each app is unlocked separately. The time you left an app is kept in memory and compared with the unlock timer. Turning the screen off locks everything again.

The password is not saved as text. It is saved as a salted PBKDF2-HMAC-SHA256 hash with 210000 rounds. After 5 wrong tries there is a 30 second wait.

| file | job |
|---|---|
| LockService.java | watches which app is open |
| LockActivity.java | the lock screen |
| MainActivity.java | settings and app list |
| Store.java | settings and password hash |
