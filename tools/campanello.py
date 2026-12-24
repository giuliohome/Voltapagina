"""Fa il campanello di fine pagina, res/raw/chime.ogg: due note di campana che si spengono. Ci vogliono numpy e ffmpeg."""
import subprocess

import numpy as np

RATE = 44_100
time = np.arange(int(1.5 * RATE)) / RATE


def bell(note, start, loud):
    """Una campana non ha le armoniche di una corda: i suoi suoni stanno a distanze storte, e i più acuti durano meno."""
    at = np.clip(time - start, 0, None)
    parts = [(1, 1, 3.2), (2, 0.55, 4.5), (2.4, 0.22, 6), (3, 0.18, 7.5), (4.5, 0.1, 11)]
    sound = sum(size * np.sin(2 * np.pi * note * ratio * at) * np.exp(-fade * at) for ratio, size, fade in parts)
    return loud * sound * np.minimum(at / 0.004, 1)


sound = bell(659.3, 0, 1) + bell(880, 0.16, 0.9)
sound *= np.minimum((time[-1] - time) / 0.2, 1)
sound = (sound / np.abs(sound).max() * 0.5 * 32767).astype("<i2")
subprocess.run(
    ["ffmpeg", "-y", "-loglevel", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1", "app/src/main/res/raw/chime.ogg"],
    input=sound.tobytes(), check=True,
)
