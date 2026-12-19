# MediSnap sur TikTok

Deux vidéos verticales de 25 secondes, 1080 × 1920, 24 images/s, voix française et sous-titres intégrés.

- [MediSnap Vigilance](MediSnap-Vigilance.mp4) · [ZIP](MediSnap-Vigilance.zip) — accueil, scan, rappels, historique et alertes.
- [Version initiale](MediSnap.mp4) · [ZIP](MediSnap.zip) — scan, rappels et historique.

Les scènes sont fictives. Les photos et la voix sont générées par IA. Les écrans proviennent des captures de démonstration de l’application. Les alertes affichées sont des exemples.

## Refaire le montage

Depuis `marketing/tiktok` dans le dépôt complet, sous Linux avec Python 3, FFmpeg (libx264), ffprobe et la police DejaVu Sans Bold installés, exécuter

```bash
python -m pip install numpy Pillow
python -m zipfile -e Sources.zip sources
bash sources/rebuild.sh
```

Les deux MP4 sont écrits dans `sources/output`. Les scripts film.py et film2.py règlent les plans et les sous-titres. Les scripts mix.py et mix2.py produisent la musique et assemblent les voix WAV incluses.

Voix synthétisée avec [Piper fr_FR-siwis-medium](https://huggingface.co/rhasspy/piper-voices/tree/main/fr/fr_FR/siwis/medium), corpus [SIWIS French Speech Synthesis Database](https://datashare.is.ed.ac.uk/handle/10283/2353), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Les scripts facultatifs de synthèse voice.py et speak.py nécessitent piper-tts et les fichiers du modèle renommés fr.onnx et fr.onnx.json dans le dossier work.
