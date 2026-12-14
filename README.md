# Scripting 404 — Game Recorder

Perekam layar fokus game untuk Android 10+ (diuji target: vivo Y19s, Android 16).

- Audio diambil hanya dari app/game yang dipilih (AudioPlaybackCapture per-UID)
- Video HEVC/H.264, hingga 60-90 fps, bitrate bisa diatur
- Tombol melayang (ketuk=rekam, ketuk lagi=jeda, kotak merah=berhenti, timer, sembunyi otomatis) + satu notifikasi (Jeda / Berhenti), intro kecil di kanan atas
- Shizuku (opsional): auto-izin, kecualikan hemat baterai, auto-pilih app yang sedang dibuka
- Hasil: `Movies/Scripting404`

Build otomatis lewat GitHub Actions (`.github/workflows/build.yml`) → unduh dari tab Releases atau Artifacts.
