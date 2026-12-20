"""Creates the recorded Turkish alerts of the Android app with eSpeak NG.

The created files are in the repository, so this script is only needed when an
alert text changes. Get eSpeak NG 1.52.0 from its GitHub releases and give the
path of the program:

    python python/make_voice_files.py "C:/Program Files/eSpeak NG/espeak-ng.exe"
"""

import subprocess
import sys
import tempfile
import wave
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "android-app" / "app" / "src" / "main" / "voice-assets" / "voice"

WORDS_PER_MINUTE = 165
SILENCE = 200  # Samples below this value at the start and the end are removed.
PEAK = 0.9 * 32767

# These texts must be the same as in DecisionEngine.java and strings.xml.
# VoiceFilesTest checks this.
VEHICLES = ["araba", "kamyon", "otobüs", "motosiklet", "bisiklet"]
OBJECTS = ["insan", "sandalye", "koltuk", "masa", "yatak", "bank", "saksı",
           "bavul", "köpek", "kedi"]
SMALL_OBJECTS = ["şişe"]
MESSAGES = [
    "Kameraya bağlanılıyor",
    "Kamera adresini girin",
    "Ses kapatıldı",
    "Kamera bağlandı",
    "Görüntü geri geldi",
    "Dikkat, görüntü dondu",
    "Dikkat, kamera bağlantısı yok",
    "Kameraya ulaşılamıyor",
    "Kamera durduruldu",
    "Dikkat, nesne tespiti durdu",
    "Ses açık",
]


def make_texts():
    texts = list(MESSAGES)
    for name in VEHICLES + OBJECTS + SMALL_OBJECTS:
        texts.append(f"Dikkat! Önünüzde yakın {name}")
    for name in VEHICLES + OBJECTS:
        texts += [f"Önünüzde {name}", f"Solunuzda yakın {name}", f"Sağınızda yakın {name}"]
    for name in VEHICLES:
        texts += [f"Solunuzda {name}", f"Sağınızda {name}"]
    return texts


def file_name(text):
    ascii_text = text.lower().translate(str.maketrans("çğıöşü ", "cgiosu_", "!,"))
    if not ascii_text.replace("_", "").isascii():
        raise ValueError(f"Unexpected letter in: {text}")
    return ascii_text + ".wav"


def speak(program, text, folder):
    """Returns the sample rate and the samples of one spoken text."""
    target = folder / file_name(text)
    source = target.with_suffix(".txt")
    source.write_text(text, encoding="utf-8")
    data = Path(program).parent
    subprocess.run([program, f"--path={data}", "-v", "tr", "-b", "1",
                    "-s", str(WORDS_PER_MINUTE), "-f", str(source), "-w", str(target)],
                   check=True, timeout=20)
    with wave.open(str(target)) as file:
        if file.getnchannels() != 1 or file.getsampwidth() != 2:
            raise ValueError("Expected 16-bit mono sound")
        return file.getframerate(), np.frombuffer(file.readframes(file.getnframes()), np.int16)


def clean(samples):
    """Removes the silence at both ends, because it would delay the alert."""
    loud = np.flatnonzero(np.abs(samples.astype(np.int32)) > SILENCE)
    samples = samples[loud[0]:loud[-1] + 1].astype(np.float64)
    return (samples * PEAK / np.abs(samples).max()).astype("<i2")


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    OUTPUT.mkdir(parents=True, exist_ok=True)
    for old in OUTPUT.glob("*.wav"):
        old.unlink()
    rows, total = [], 0
    with tempfile.TemporaryDirectory() as folder:
        texts = make_texts()
        with ThreadPoolExecutor(4) as pool:
            sounds = list(pool.map(lambda t: speak(sys.argv[1], t, Path(folder)), texts))
        for text, (rate, samples) in zip(texts, sounds):
            samples = clean(samples)
            with wave.open(str(OUTPUT / file_name(text)), "wb") as file:
                file.setnchannels(1)
                file.setsampwidth(2)
                file.setframerate(rate)
                file.writeframes(samples.tobytes())
            rows.append(f"{file_name(text)}\t{text}\n")
            total += samples.size / rate
    (OUTPUT / "texts.tsv").write_text("".join(rows), encoding="utf-8", newline="\n")
    print(f"{len(rows)} files, {total / len(rows):.1f} seconds on average")


if __name__ == "__main__":
    main()
