"""Crée l’archive de test originale CC0. Les entrées sont volontairement inversées."""
from pathlib import Path
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1], "w") as archive:
    for name in ("page-2.png", "page-1.png"):
        archive.writestr(zipfile.ZipInfo(name), Path(__file__).with_name(name).read_bytes())
