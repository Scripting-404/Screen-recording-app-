package com.scripting404.recorder;

/** Contoh kode intro siap pakai. Dipilih dari tombol "Contoh" di editor, lalu bebas diubah. */
final class IntroPresets {
    static final String[] NAMES = {
            "Terminal kartu (bawaan kecil)",
            "Terminal layar penuh (bawaan)",
            "Minimal",
            "Neon",
            "Mata",
            "Layar penuh: hitung mundur",
            "Layar penuh: pelangi"
    };

    static String code(int i) {
        switch (i) {
            case 1: return FULL_TERMINAL;
            case 2: return MINIMAL;
            case 3: return NEON;
            case 4: return EYE;
            case 5: return COUNTDOWN;
            case 6: return RAINBOW;
            default: return IntroScript.DEFAULT_CODE;
        }
    }

    static final String FULL_TERMINAL = """
-- Intro layar penuh Scripting 404 (Lua). Semua bagian bisa diubah.
-- Variabel: target, video, audio, res, fps, codec, bitrate, device, date, time
local SPEED, GAP, START, HOLD = 26, 160, 500, 1500
local CYAN, RED, TXT = "#67E8F9", "#FF3B5C", "#E5E9F0"

local lines = {
  { '$ rec --target "' .. target .. '"', CYAN },
  { "> video  " .. video, TXT },
  { "> audio  " .. audio, TXT },
  { "● REC started", RED },
}

g.font("mono")
local starts, acc, widest = {}, START, 0
for i, l in ipairs(lines) do
  starts[i] = acc
  acc = acc + g.len(l[1]) * SPEED + GAP
  widest = math.max(widest, g.measure(l[1] .. "▌", 16, true))
end
local DUR = acc + HOLD
local W, H = screen.w, screen.h
local X = math.max(14, (W - widest) / 2)

intro = { w = W, h = H, duration = DUR + 400, pos = "full", from = "none", enter = 300, exit = 400 }

function draw(t)
  local fade = ease_out(clamp(t / 300, 0, 1)) * (1 - ease_in(clamp((t - DUR) / 400, 0, 1)))
  g.color(0, 0, 0, 215 * fade); g.rect(0, 0, W, H)
  g.color(255, 59, 92, 40 * fade); g.rect(0, (t / 6) % H, W, 2)
  g.alpha(fade)

  g.font("mono")
  g.color("#9AA4B8"); g.text("scripting404 ~ rec", X, H / 2 - 100, 12)
  g.color(255, 59, 92, 255 * (1 - 0.7 * pulse(t, 900))); g.circle(X - 10, H / 2 - 104, 4)

  for i, l in ipairs(lines) do
    local s = l[1]
    local n = g.len(s)
    local rel = t - starts[i]
    local shown = ""
    if rel >= 0 then
      if rel / SPEED + 1 < n then
        shown = typewrite(s, rel, SPEED) .. "▌"
      elseif i == #lines then
        shown = s .. (blink(rel - n * SPEED, 420) and "▌" or " ")
      else
        shown = s
      end
    end
    g.color(l[2])
    g.text(shown, X, H / 2 - 56 + (i - 1) * 30, 16, true)
  end

  g.color(RED); g.rect(0, H - 4, W * clamp(1 - t / DUR, 0, 1), 4)
  g.alpha(1)
end
""";

    private static final String MINIMAL = """
-- Minimal: satu pil kecil di kanan atas
intro = { w = 250, h = 56, duration = 3000, pos = "tr", from = "right" }

function draw(t)
  g.color("#090D16F2"); g.rect(0, 0, 250, 56, 28)
  g.color("#FF3B5C"); g.circle(28, 28, 7 + 3 * pulse(t, 900))
  g.color("white"); g.text("REC", 48, 33, 15, true)
  g.color("dim"); g.text(target, 92, 33, 13)
end
""";

    private static final String NEON = """
-- Neon: kartu dari atas tengah dengan garis gradien dan cincin berdenyut
local W, H = 300, 92
intro = { w = W, h = H, duration = 3800, pos = "tc", from = "top", top = 40 }

function draw(t)
  g.color("#0B0F1AF0"); g.rect(0, 0, W, H, 20)
  g.gradient(0, 0, W, 0, "#FF3B5C", "#7C3AED")
  g.frame(1, 1, W - 2, H - 2, 20, 2)
  g.gradient()
  g.color("#FF3B5C")
  g.ring(46, H / 2, 20 + 4 * pulse(t, 1000), 3)
  g.circle(46, H / 2, 10)
  g.color("white")
  g.text(typewrite("REC  " .. target, t - 300, 30), 84, 40, 17, true)
  g.color("#9AA4B8")
  g.text(video, 84, 64, 12.5)
end
""";

    private static final String EYE = """
-- Mata: logo mata yang melirik ke sana-sini dan berkedip
local W, H = 240, 96
intro = { w = W, h = H, duration = 3600, pos = "cc", from = "none", enter = 350, exit = 350 }

function draw(t)
  local lid = 1
  local b = t % 1900
  if b < 180 then lid = 1 - 0.9 * math.sin(b / 180 * math.pi) end

  g.color("#090D16F2"); g.rect(0, 0, W, H, 20)
  g.color("#FF3B5C"); g.frame(0.5, 0.5, W - 1, H - 1, 20, 1.5)

  local cx, cy = 56, H / 2
  g.color("#F2F5FA")
  g.oval(cx - 34, cy - 22 * lid, 68, 44 * lid)
  if lid > 0.5 then
    local ox = 10 * math.sin(t / 430)
    local oy = 3 * math.sin(t / 310)
    g.color("#FF3B5C"); g.circle(cx + ox, cy + oy, 12)
    g.color("#090D16"); g.circle(cx + ox, cy + oy, 5.5)
    g.color("white"); g.circle(cx + ox - 3, cy + oy - 4, 2)
  end

  g.color("white"); g.text("SCRIPTING 404", 108, 44, 15, true)
  g.color("#9AA4B8"); g.text("REC " .. target, 108, 64, 12.5)
end
""";

    private static final String COUNTDOWN = """
-- Layar penuh: hitung mundur 3-2-1, lalu REC
intro = { w = screen.w, h = screen.h, duration = 3800, pos = "full", from = "none", enter = 250, exit = 400 }
local W, H = screen.w, screen.h

function draw(t)
  g.color(0, 0, 0, 170 * (1 - ease_in(clamp((t - 3200) / 600, 0, 1))))
  g.rect(0, 0, W, H)

  local n = 3 - math.floor(t / 900)
  local ph = (t % 900) / 900
  if n >= 1 then
    g.color("#FF3B5C")
    g.alpha(1 - ph)
    g.ring(W / 2, H / 2, 70 + 60 * ease_out(ph), 4)
    g.alpha(1)
    g.push()
    g.move(W / 2, H / 2)
    g.zoom(1.5 - 0.5 * ease_out(ph))
    g.color("white")
    g.text(tostring(n), 0, 38, 110, true, "c")
    g.pop()
  else
    g.color("#FF3B5C"); g.circle(W / 2 - 70, H / 2, 10 + 3 * pulse(t, 600))
    g.color("white"); g.text("REC " .. target, W / 2 - 50, H / 2 + 8, 24, true)
  end
end
""";

    private static final String RAINBOW = """
-- Layar penuh: garis pelangi menyapu layar lalu teks muncul di tengah
intro = { w = screen.w, h = screen.h, duration = 3600, pos = "full", from = "none", enter = 200, exit = 500 }
local W, H = screen.w, screen.h

function draw(t)
  local k = ease_out(t / 1400)
  for i = 0, 23 do
    local y = i * H / 24
    g.color(hsv(i * 15 + t / 8, 0.8, 1))
    g.alpha(0.55)
    g.rect(0, y, W * k, H / 24 - 2)
  end
  g.alpha(1)
  g.color(0, 0, 0, 150); g.rect(0, H / 2 - 50, W, 100)
  g.color("white")
  g.text(typewrite("SCRIPTING 404", t - 900, 40), W / 2, H / 2 + 4, 26, true, "c")
  g.color("#FF3B5C")
  g.text("REC " .. target, W / 2, H / 2 + 34, 15, true, "c")
end
""";
}
