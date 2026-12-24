"""Toglie dalla rete che legge i caratteri che non servono: ne conosce quasi settemila, restano quelli delle lingue europee.

In fondo alla rete c'è un'uscita per ogni carattere. Si tengono solo quelle scelte: per loro i conti restano gli stessi, e il
file si dimezza. Si parte dai due file di PP-OCRv6_tiny_rec in ONNX, e ci vogliono i pacchetti onnx e pyyaml:

    python tools/alfabeto.py inference.onnx inference.yml
"""

import pathlib
import sys
import unicodedata

import numpy as np
import onnx
import yaml
from onnx import numpy_helper

MODELS = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/models"
SIGNS = set("–—‘’“”„‚«»‹›…·•§°ªº¿¡€£$¢¥†‡№™©®½¼¾×÷±′″¹²³⁰⁴⁵⁶⁷⁸⁹‐")


def is_useful(character):
    if len(character) != 1:
        return False
    if " " <= character <= "~" or character in SIGNS:
        return True
    name = unicodedata.name(character, "")
    return unicodedata.category(character).startswith("L") and name.startswith("LATIN") and "FULLWIDTH" not in name


def keep_outputs(model, kept, count):
    """Lascia le uscite [kept], dappertutto dove la rete ne ha [count]: nei pesi e nella forma del risultato."""
    for tensor in model.graph.initializer:
        if count in tensor.dims:
            weights = np.take(numpy_helper.to_array(tensor), kept, axis=list(tensor.dims).index(count))
            tensor.CopyFrom(numpy_helper.from_array(weights, tensor.name))
    for output in model.graph.output:
        for size in output.type.tensor_type.shape.dim:
            if size.dim_value == count:
                size.dim_value = len(kept)
    del model.graph.value_info[:]


def main(network, settings):
    # Con BaseLoader resta tutto testo: se no le cifre diventano numeri.
    known = yaml.load(pathlib.Path(settings).read_text(encoding="utf-8"), Loader=yaml.BaseLoader)["PostProcess"]["character_dict"]
    # La prima uscita vuol dire «niente», l'ultima è lo spazio.
    count = len(known) + 2
    useful = [place for place, character in enumerate(known, 1) if is_useful(character)]
    model = onnx.load(network)
    keep_outputs(model, [0, *useful, count - 1], count)
    onnx.save(model, MODELS / "read.onnx")
    letters = "".join(known[place - 1] for place in useful)
    (MODELS / "letters.txt").write_text(letters, encoding="utf-8", newline="")
    print(f"da {len(known)} caratteri a {len(letters)}")


if __name__ == "__main__":
    main(*sys.argv[1:3])
