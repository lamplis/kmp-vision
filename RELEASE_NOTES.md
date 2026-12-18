## Summary

1.0.2 fixes photo capture and gallery behavior on device. It does not remove or rename public APIs.

- The Android gallery opens the system photo picker.
- iOS camera orientation stays stable on foldable layouts.
- iOS still capture is prepared on the main thread, so a captured photo is the picture from the camera rather than a blank frame.
- The iOS gallery asks for photo access, leaves a way back when access is denied, and loads the 60 newest local thumbnails instead of the whole library.
- The sample Read text screen captures one photo and lists the recognized lines.
