# Scripting 404 — Game Recorder

Perekam layar fokus game untuk Android 10+ (diuji target: vivo Y19s, Android 16).

- Audio diambil hanya dari app/game yang dipilih (AudioPlaybackCapture per-UID)
- Video HEVC/H.264, hingga 60-90 fps, bitrate bisa diatur
- Tombol melayang (ketuk=rekam, ketuk lagi=jeda, kotak merah=berhenti, timer, sembunyi otomatis) + satu notifikasi (Jeda / Berhenti), intro kecil di kanan atas
- Shizuku (opsional): auto-izin, kecualikan hemat baterai, auto-pilih app yang sedang dibuka
- Tombol melayang berbentuk mata: pupil bergerak acak, sesekali berkedip; tetap tampil setelah layar diputar
- Mode audio: Aplikasi, Mikrofon, Aplikasi + Mikrofon, Sistem, Sistem + Mikrofon (+ volume mikrofon)
- Intro ikut terekam ke dalam video (semua mode), kodenya bisa diedit di aplikasi: simpan / reset ke bawaan / pratinjau
- Lokasi simpan: Galeri HP (nama folder bebas) atau folder pilihan di memori internal / kartu SD (bisa buat folder baru)
- UI aplikasi memakai layar penuh (edge-to-edge, termasuk area poni dan bilah navigasi)
- Hasil bawaan: `Movies/Scripting404`

## Kode intro
Satu baris = satu baris kartu. Awali baris dengan `[cyan] [white] [red] [green] [yellow] [dim]` atau `[#RRGGBB]`.
Perintah: `#title teks`, `#hold ms`, `#speed ms`, `#pos tl|tr|bl|br|c`.
Variabel: `{target} {video} {audio} {res} {fps} {codec} {bitrate} {device} {date} {time}`.

Build otomatis lewat GitHub Actions (`.github/workflows/build.yml`) → unduh dari tab Releases atau Artifacts.
