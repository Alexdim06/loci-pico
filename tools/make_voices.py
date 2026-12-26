# Reads the names and questions of the ready-made rooms aloud, offline (Qwen3-TTS CustomVoice, Apache-2.0).
# <python with mlx-audio, numpy> tools/make_voices.py <part> <parts>   writes app/app/src/main/assets/voice/*.wav, 16 kHz mono
import json, re, sys, os, glob, wave
import numpy as np
os.environ['HF_HUB_OFFLINE'] = '1'
from mlx_audio.tts.utils import load_model
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
out = os.path.join(root, 'app/app/src/main/assets/voice'); os.makedirs(out, exist_ok=True)
rooms = [r for f in sorted(glob.glob(os.path.join(root, 'core/src/main/resources/**/*.json'), recursive=True)) for r in (lambda d: [d] if isinstance(d, dict) else [])(json.load(open(f)))]
jobs = [(f"{p}{r['id']}_{c['id']}", t) for r in rooms for c in r['concepts'] for p, t in (('', re.sub(r'\s*\(.*?\)', '', c['title']).rstrip('.!?') + '.'), ('q_', c['question']))]
part, parts = int(sys.argv[1]), int(sys.argv[2])
m = load_model('mlx-community/Qwen3-TTS-12Hz-1.7B-CustomVoice-4bit')
RATE = 16000
for name, text in jobs[part::parts]:
    f = os.path.join(out, name + '.wav')
    if os.path.exists(f): continue
    best = None
    for _ in range(3):
        a = np.concatenate([np.array(r.audio) for r in m.generate(text=text.replace('CO2', 'C O two'), voice='Ryan', instruct='Warm, clear and curious, like a good museum guide.', lang_code='spanish' if name.startswith('spanish_greetings') else 'english')])
        i = np.flatnonzero(abs(a) > .01); a = a[max(0, i[0] - 400):i[-1] + 1600]
        d = abs(len(a) / m.sample_rate - (len(text) / 15 + .3))
        if best is None or d < best[0]: best = (d, a)
    a = best[1]; k = len(a)
    a = np.interp(np.arange(0, k, m.sample_rate / RATE), np.arange(k), np.convolve(a, np.ones(2) / 2, 'same')); a = a / abs(a).max() * .7
    w = wave.open(f + '.part', 'wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE); w.writeframes((a * 32767).astype('<i2').tobytes()); w.close(); os.rename(f + '.part', f)
    print(name, round(len(a) / RATE, 2), text, flush=True)
