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

Data source: TPBI (Transport Public București-Ilfov), https://gtfs.tpbi.ro. Streets next to the M5 exits: © OpenStreetMap contributors (ODbL). Door sides: Wikipedia (CC BY-SA). Font: Overpass (OFL).

## Listening to the train

Off until the traveller switches it on. "Urmează stația X" is a recording, so the phone does not have to understand it: it compares
the sound with what it heard when a train left for the same station before (`Sound.java`, `Voices.java`, `Ear.java`).

- What is kept is a rough picture of the 50 seconds around each departure: 31 numbers, 50 times a second. The sound itself is thrown away at once.
- Two departures for the same station give one announcement: the part they share that is not heard before other stations. Only trips that were proved right are learned from.
- A name counts when it is alike enough and clearly more alike than every other station. Then it corrects the count, or says that this is the wrong train.
- Tested on a computer with a synthetic Romanian voice under synthetic train noise: 12 stations, learned after two rides, then 28 to 35 of 36 named and none wrong. **Not yet tested on a real train.**
- Turning the sound into text was tried too (Whisper tiny and base, on the phone's scale): at most 10 of 29 names in the same noise. Not used.

## To be confirmed in the stations

- Academia Militară: which street the exits A, B and C lead to.
- Parc Drumul Taberei: the letters of the exits on the north side and at the tram stop, and where E is.
- Berceni: Peron 1 towards Pipera, Peron 2 towards Tudor Arghezi.
- Eroilor (M1, M3) and Nicolae Grigorescu: the side the doors open on.
