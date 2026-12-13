I would like to have an android app for a very specific use-case:
I have the photos I took with my Nikon Z50ii (JPEGs) on this machine and the folder is accessible via SMB from my android phone.
The app that I'm currently using is Material files [1] - it connects to smb and when I see a picture I "share" it with Snapseed,
do touch-ups and Snapseed exports it to a folder so it gets uploaded to ente.

The downside is that material files doesn't do caching with the pictures - 12MB per picture takes astoundingly long to load, but I'd like to look through the
photo folder without having to wait. Also, I don't need all the other file functionality - I just want to look through them and share them to snapseed when I find a good shot.

Interestingly, I found that when I share pictures to snapseed with other apps, the GPS coordinates (and possibly other EXIF data) is removed. Do you know what that is happening?
Obviously I want to keep all the EXIF data! (It happens in the sharing process somehow, snapseed doesn't seem to be the culprit).

As a convenience feature I'd like to be able to see what photos I still have to go through and what's already done.
And it would be nice to select what I would like to do next, so I can cache whole folders on the phone.
Maybe some kind of a sync feature would be good, for "offline" use (smb is only accessible when I'm inside the home LAN).
The status (which photos are already seen and which ones are still to-do) could be saved in a sqlite file or something. But maybe that's too much?

And finally: we're on FreeBSD here. Is it even possible to compile android apks on FreeBSD?

[1] https://github.com/zhanghai/materialfiles
