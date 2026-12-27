# Bucharest metro, Android test version

An unofficial app for the Bucharest metro. It finds the station you are in, gives the line, direction and platform, counts the stations with the screen off, and says when to get off.

- `app/src/main/assets/www`: the screens and the metro data, the same page as the web version (`python3 sync.py FOLDER` copies it in).
- `Ride.java`, `Trip.java`, `Steps.java`: counting stations from the shaking of the train. No Android in them, so they can be tested with plain Java.
- `Sense.java`, `Radio.java`: position, cells and Wi-Fi. A cell is linked to a station only after a trip was proved right.
- `TripService.java`: follows the trip in the background and sends the alerts.
- `MapsLink.java`: reads a place shared from Google Maps.

Trips stay on the phone, unless the traveller sends the test file. `test.keystore` is a public test key, not for a release.

Every push to the branch `metro-app` builds the app and puts it under Releases, `metro-test`.

`data.js` is made by `data/make.py` from the open timetable data of the Bucharest region: platforms, exits, toilets, minutes. The data says it is valid until 5 January 2027, so run it again with a new file then.

Data source: TPBI (Transport Public București-Ilfov), https://gtfs.tpbi.ro. Door sides: Wikipedia (CC BY-SA). Font: Overpass (OFL).
