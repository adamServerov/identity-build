"""Copies fresh screenshots into every store folder: flat RGB PNGs, best picture first. Usage: place.py <screenshots folder>"""
import pathlib, shutil, sys
from PIL import Image
src, out = pathlib.Path(sys.argv[1]), pathlib.Path('Publishing')
pick = ['1-today', '4-documents', '2-journal', '3-missions', '6-stats']  # the order they appear on the store page
for store in ('RuStore', 'NashStore', 'Google-Play', 'Huawei-AppGallery', 'Samsung-Galaxy-Store', 'APKPure', 'Uptodown'):
    for lang in ('ru', 'en'):
        d = out / store / 'screenshots' / lang; shutil.rmtree(d, ignore_errors=True); d.mkdir(parents=True)
        for n, name in enumerate(pick, 1): Image.open(src / ('1x2' if store.startswith('Samsung') else '9x16') / lang / (name + '.png')).convert('RGB').save(d / f'{n}-{name[2:]}.png', optimize=True)
