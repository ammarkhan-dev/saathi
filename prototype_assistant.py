import os, time, base64, wave, requests, subprocess
KEY = os.environ["GEMINI_API_KEY"]
BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
CHAT_MODEL = "gemini-3.5-flash"
TTS_MODELS = ["gemini-3.8-flash-tts", "gemini-2.5-flash-preview-tts"]
VOICES = [
 ("Kore", "लड़की, साफ़ और दमदार"),
 ("Zephyr", "लड़की, हल्की और चमकदार"),
 ("Aoede", "लड़की, आराम से बोलने वाली"),
 ("Leda", "लड़की, जवान आवाज़"),
 ("Sulafat", "लड़की, गर्मजोशी वाली"),
 ("Puck", "लड़का, मस्त और खुशमिज़ाज"),
 ("Charon", "लड़का, समझाने वाला"),
 ("Fenrir", "लड़का, जोशीला"),
 ("Orus", "लड़का, पक्का और दमदार"),
 ("Achird", "लड़का, दोस्ताना"),
]
VFILE = os.path.expanduser("~/.voice")
WAV = os.path.expanduser("~/out.wav")
SYS = "तुम एक दोस्त जैसे हिंदी असिस्टेंट हो। छोटे, बोलचाल वाले जवाब दो।"
history = []

def get_voice():
    try:
        return open(VFILE).read().strip() or "Kore"
    except Exception:
        return "Kore"

def speak(text):
    voice = get_voice()
    for m in TTS_MODELS:
        try:
            body = {"contents": [{"parts": [{"text": text}]}],
                    "generationConfig": {"responseModalities": ["AUDIO"],
                    "speechConfig": {"voiceConfig": {"prebuiltVoiceConfig": {"voiceName": voice}}}}}
            d = requests.post(BASE + m + ":generateContent?key=" + KEY, json=body, timeout=90).json()
            pcm = base64.b64decode(d["candidates"][0]["content"]["parts"][0]["inlineData"]["data"])
            with wave.open(WAV, "wb") as w:
                w.setnchannels(1); w.setsampwidth(2); w.setframerate(24000)
                w.writeframes(pcm)
            subprocess.run(["termux-media-player", "play", WAV])
            return
        except Exception:
            continue
    print("(इंसानी आवाज़ अभी नहीं चली, रोबोट आवाज़ में बोल रहा हूँ)")
    subprocess.run(["termux-tts-speak", text])

def ask(text):
    history.append({"role": "user", "parts": [{"text": text}]})
    body = {"system_instruction": {"parts": [{"text": SYS}]}, "contents": history}
    for i in range(5):
        try:
            d = requests.post(BASE + CHAT_MODEL + ":generateContent?key=" + KEY, json=body, timeout=60).json()
        except Exception:
            d = {}
        if "candidates" in d:
            ans = d["candidates"][0]["content"]["parts"][0]["text"]
            history.append({"role": "model", "parts": [{"text": ans}]})
            return ans
        time.sleep(3)
    return "अभी सर्वर पर भीड़ है, थोड़ी देर बाद कोशिश करो।"

def pick_voice():
    print("आवाज़ चुनो:")
    for i, (n, d) in enumerate(VOICES, 1):
        print(i, n, "-", d)
    c = input("नंबर लिखो: ").strip()
    if c.isdigit() and 1 <= int(c) <= len(VOICES):
        v = VOICES[int(c) - 1][0]
        open(VFILE, "w").write(v)
        print("चुनी हुई आवाज़:", v)
        speak("नमस्ते भाई, मेरी आवाज़ कैसी लग रही है?")
    else:
        print("गलत नंबर, पुरानी आवाज़ ही रहेगी।")

print("बात करो। आवाज़ बदलने के लिए voice लिखो, बंद करने के लिए exit।")
while True:
    t = input("तुम: ").strip()
    if t in ("exit", "quit"):
        break
    if t == "voice":
        pick_voice()
        continue
    if not t:
        continue
    a = ask(t)
    print("असिस्टेंट:", a)
    speak(a)
