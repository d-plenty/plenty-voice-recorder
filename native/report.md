# Native check

## Models

| Model | Bytes | SHA-256 | First bytes |
| --- | --- | --- | --- |
| English-39 | 43550795 | 4b5480aa1b14a7efc5b578ef176510970a898049671c3cd237285b3e3f6bfbfc | 6c6d6767 |
| English-74 | 81781811 | e9b4b7b81b8a28769e8aa9962aa39bb9f21b622cf6a63982e93f065ed5caf1c8 | 6c6d6767 |
| English-244 | 264477561 | 58fbe949992dafed917590d58bc12ca577b08b9957f0b3e0d7ee71b64bed3aa8 | 6c6d6767 |

## Transcribing samples/jfk.wav (11 s)

### English-39, audio_ctx 0
```
multilingual=0 took=690ms
0	8000	 And so my fellow Americans ask not what your country can do for you
8000	11000	 ask what you can do for your country.
```

### English-39, audio_ctx 768
```
multilingual=0 took=343ms
0	8000	 And so my fellow Americans ask not what your country can do for you
8000	11000	 ask what you can do for your country.
```

### English-74, audio_ctx 0
```
multilingual=0 took=1550ms
0	11000	 And so my fellow Americans, ask not what your country can do for you, ask what you can do for your country.
```

### English-74, audio_ctx 768
```
multilingual=0 took=680ms
0	11000	 And so my fellow Americans, ask not what your country can do for you, ask what you can do for your country.
```

### English-244, audio_ctx 0
```
multilingual=0 took=4937ms
0	8000	 And so, my fellow Americans, ask not what your country can do for you.
8000	11000	 Ask what you can do for your country.
```

### English-244, audio_ctx 768
```
multilingual=0 took=2370ms
0	8000	 And so, my fellow Americans, ask not what your country can do for you.
8000	11000	 Ask what you can do for your country.
```

## MP3
- st44.wav at 192 kbps: mp3,44100,2,192000 11.049792 
- mo8.wav at 64 kbps: mp3,8000,1,64000 11.160000 
- mo48.wav at 128 kbps: mp3,48000,1,128000 11.040000 
- app/src/main/cpp/whisper.cpp/samples/jfk.wav at 128 kbps: mp3,16000,1,128000 11.088000 
