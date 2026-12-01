#!/usr/bin/env python3
"""
Generates the app's sounds in core/audio/src/main/res/raw/.

    python3 tools/audio/make_sounds.py /path/to/kenney_casino-audio.zip

Card sounds come from Kenney's "Casino Audio" pack (CC0),
available at https://opengameart.org/content/54-casino-sound-effects-cards-dice-chips
The others (count, celebration, victory, rejected move) are synthesised here.
Requires ffmpeg with libvorbis.
"""
import array
import hashlib
import math
import random
import struct
import subprocess
import sys
import tempfile
import wave
import zipfile
from pathlib import Path

SHA256 = "f36250766ac5bc378c13708ddf12a23a8e54a3251f8d482c7536e51b5dbafa18"
OUTPUT = Path(__file__).resolve().parents[2] / "core/audio/src/main/res/raw"
RATE = 44_100

# name in the app: (file in the pack, maximum length in seconds)
SAMPLES = {
    **{f"audio_slide_{i}": (f"Audio/card-slide-{n}.ogg", 0.32) for i, n in enumerate((1, 6, 7, 8, 3), 1)},
    **{f"audio_place_{i}": (f"Audio/card-place-{i}.ogg", 0.36) for i in range(1, 5)},
    **{f"audio_gather_{i}": (f"Audio/card-shove-{i}.ogg", 0.55) for i in range(1, 4)},
    "audio_shuffle": ("Audio/card-shuffle.ogg", 1.1),
    # Poker chips.
    **{f"audio_chips_{i}": (f"Audio/chip-lay-{i}.ogg", 0.4) for i in range(1, 4)},
    **{f"audio_pot_{i}": (f"Audio/chips-handle-{n}.ogg", 0.7) for i, n in enumerate((1, 3), 1)},
}


def onset(source: Path) -> float:
    """Where the sound really starts: the first instant above 18% of the peak."""
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(source), "-ac", "1", "-ar", str(RATE), "-f", "s16le", "-"],
        check=True, capture_output=True,
    ).stdout
    samples = array.array("h", raw)
    window = RATE // 100
    levels = [max(map(abs, samples[i:i + window])) for i in range(0, len(samples) - window, window)]
    threshold = max(levels) * 0.18
    first = next(i for i, level in enumerate(levels) if level > threshold)
    return max(0.0, first * 0.01 - 0.012)


def encode(source: Path, name: str, start: float, length: float) -> None:
    fade = min(0.12, length / 3)
    subprocess.run(
        [
            "ffmpeg", "-v", "error", "-y", "-i", str(source),
            "-af",
            f"atrim=start={start:.3f}:duration={length},asetpts=PTS-STARTPTS,"
            f"afade=t=in:d=0.004,afade=t=out:st={length - fade:.3f}:d={fade:.3f}",
            "-ac", "1", "-ar", str(RATE), "-c:a", "libvorbis", "-q:a", "4",
            # No timestamps or versions in the file: regenerating it gives the same bytes.
            "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
            str(OUTPUT / f"{name}.ogg"),
        ],
        check=True,
    )


def tone(length: float, voices) -> list[float]:
    """Sum of voices (start, frequency, amplitude, decay in seconds, partials)."""
    samples = [0.0] * int(length * RATE)
    for start, frequency, amplitude, decay, partials in voices:
        first = int(start * RATE)
        for index in range(first, len(samples)):
            t = (index - first) / RATE
            envelope = min(1.0, t / 0.002) * math.exp(-t / decay)
            if envelope < 1e-4 and t > 0.01:
                break
            value = sum(weight * math.sin(2 * math.pi * frequency * ratio * t) for ratio, weight in partials)
            samples[index] += amplitude * envelope * value
    return samples


def synthesise() -> dict[str, list[float]]:
    bell = ((1.0, 1.0), (2.0, 0.35), (3.01, 0.15), (4.2, 0.06))
    wood = ((1.0, 1.0), (1.53, 0.55), (2.71, 0.2))
    noise = random.Random(40)
    tick = tone(0.06, [(0, 1450, 0.34, 0.008, wood)])
    for i in range(int(0.003 * RATE)):
        tick[i] += (noise.random() - 0.5) * 0.25 * (1 - i / (0.003 * RATE))
    # Rising E major: the celebration.
    cheer = tone(1.2, [(i * 0.075, f, 0.2, 0.28, bell) for i, f in enumerate((659.26, 830.61, 987.77, 1318.51))])
    # Little fanfare in C for victory, with the final chord held.
    win = tone(
        1.7,
        [(0.0, 523.25, 0.2, 0.18, bell), (0.14, 659.26, 0.2, 0.18, bell), (0.28, 783.99, 0.2, 0.2, bell)]
        + [(0.46, f, 0.14, 0.5, bell) for f in (523.25, 659.26, 783.99, 1046.5)],
    )
    # A low, discreet "no".
    reject = tone(0.2, [(0.0, 170, 0.4, 0.045, ((1.0, 1.0), (2.0, 0.2))), (0.07, 130, 0.38, 0.05, ((1.0, 1.0),))])
    return {"audio_tick": tick, "audio_cheer": cheer, "audio_win": win, "audio_reject": reject}


def write_wav(path: Path, samples: list[float]) -> None:
    peak = max(1.0, max(abs(s) for s in samples) / 0.95)
    with wave.open(str(path), "wb") as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(RATE)
        file.writeframes(b"".join(struct.pack("<h", int(s / peak * 32767)) for s in samples))


def main() -> None:
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    archive = Path(sys.argv[1])
    digest = hashlib.sha256(archive.read_bytes()).hexdigest()
    if digest != SHA256:
        sys.exit(f"{archive}: sha256 {digest}, expected {SHA256}")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporary, zipfile.ZipFile(archive) as package:
        work = Path(temporary)
        for name, (member, length) in SAMPLES.items():
            source = work / f"{name}.ogg"
            # Read only the requested member and write it under our own name.
            source.write_bytes(package.read(member))
            # Drop the initial silence: the sound must start with the card.
            encode(source, name, onset(source), length)
        for name, samples in synthesise().items():
            source = work / f"{name}.wav"
            write_wav(source, samples)
            encode(source, name, 0.0, len(samples) / RATE)
    total = sum(f.stat().st_size for f in OUTPUT.glob("audio_*.ogg"))
    print(f"{len(list(OUTPUT.glob('audio_*.ogg')))} sounds, {total // 1024} KiB in {OUTPUT}")


if __name__ == "__main__":
    main()
