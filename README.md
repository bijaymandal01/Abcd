# Nova Offline (no API key, no internet, free)

Offline voice assistant for Android. Speech: Vosk (Apache 2.0). Understanding: rules + sound-alike matching (no LLM).
The app declares NO internet permission.

## Setup
1. Download the small Indian-English Vosk model (vosk-model-small-en-in-0.4, ~36 MB) from https://alphacephei.com/vosk/models
   (check the exact name on that page). Unzip it and copy the CONTENTS (folders am, conf, graph, ivector ...)
   into app/src/main/assets/model/  so that assets/model/am and assets/model/conf exist.
2. Open this folder in Android Studio, sync, run on a real phone (Android 8+).
3. In the app tap 1 (permissions), 2 (Accessibility), 3 (battery: Unrestricted), 4 (Start).
4. Say "Hey Nova", wait for the beep, then speak. Or use the typed-command box to test without the mic.

## Commands
open <any installed app> / open camera, calendar, clock, calculator, gallery, settings, phone, contacts ...
set alarm for 7 30 am / wake me at six thirty pm / timer for ten minutes
call <contact> / message <contact> saying <text> (WhatsApp)
play <song> / search <query> / navigate to <place>
flashlight on|off / volume up|down|mute / what time is it / what's the date / battery level
open wifi|bluetooth|airplane|hotspot|location|display settings (Android won't let apps flip these)

## Safety
Alarms, calls and messages are read back and need a spoken "yes". Unsure app/contact matches are confirmed
("Do you mean Duolingo?"). Nothing is paid or purchased automatically.
