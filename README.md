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

## Kode intro (Lua)
Tombol **Contoh** di editor berisi 6 intro siap pakai (termasuk layar penuh). Mode `pos = "full"` memberi kanvas seluruh layar; tersedia juga `g.oval`, `g.radial`, bentuk bebas `g.pbegin/pline/pquad/pcubic/pfill/pstroke`, `hsv`, `rnd`, `ease_out_bounce`, `ease_out_elastic`.

Intro adalah script Lua yang menggambar sendiri kartunya. Edit di aplikasi: bagian INTRO > Kode intro (tombol Panduan, Pratinjau, Cek kode, Reset, Simpan).

```lua
intro = { w = 290, h = 120, duration = 3500, pos = "tr", from = "right" }
function draw(t)
  g.color("#090D16F2"); g.rect(0, 0, 290, 120, 14)
  g.color("#FF3B5C");   g.circle(24, 24, 8 + 3 * pulse(t, 900))
  g.color("white");     g.text("REC " .. target, 44, 29, 14, true)
end
```
