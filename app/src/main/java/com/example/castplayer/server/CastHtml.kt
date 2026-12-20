package com.example.castplayer.server

object CastHtml {

    val page = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<title>Zevio Receiver</title>
<script>
// The receiver is served over plain HTTP on the local network. If a browser
// upgrades the local address to HTTPS, return to the matching HTTP URL before
// the player makes API or WebSocket requests.
(function () {
    var host = location.hostname;
    var isPrivateLanHost = host === "localhost" || host.endsWith(".local") ||
        /^127\./.test(host) || /^10\./.test(host) || /^192\.168\./.test(host) ||
        /^172\.(1[6-9]|2[0-9]|3[01])\./.test(host);
    if (location.protocol === "https:" && isPrivateLanHost) {
        location.replace("http://" + location.host + location.pathname + location.search + location.hash);
    }
})();
</script>
<style>
:root {
    --accent: #f1f1f3;
    --accent-glow: rgba(235, 235, 240, 0.2);
    --surface: rgba(20, 20, 23, 0.58);
    --surface-strong: rgba(12, 12, 15, 0.78);
    --border: rgba(255, 255, 255, 0.18);
}

* { box-sizing: border-box; }

html, body {
    margin: 0;
    height: 100%;
    background: #000;
    color: #fff;
    font-family: "Rajdhani", "Segoe UI", system-ui, sans-serif;
    overflow: hidden;
    user-select: none;
    -webkit-user-select: none;
}

.player {
    position: relative;
    width: 100vw;
    height: 100vh;
    background: #000;
}

.player.hide-cursor {
    cursor: none;
}

video {
    width: 100%;
    height: 100%;
    object-fit: contain;
    background: #000;
    filter: brightness(var(--video-brightness, 1)) contrast(var(--video-contrast, 1));
}

video::cue {
    background: rgba(0, 0, 0, 0.72);
    color: #fff;
    font-size: 100%;
    line-height: 1.4;
}

.tap-layer {
    position: absolute;
    inset: 0;
    z-index: 1;
}

.top-row, .overlay {
    position: absolute;
    z-index: 3;
    transition: opacity 0.25s ease;
}

.hidden {
    opacity: 0;
    pointer-events: none;
}

.top-row {
    top: 0; left: 0; right: 0;
    padding: 20px 28px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    background: linear-gradient(to bottom, rgba(0,0,0,0.72), transparent);
}

.title-block {
    display: flex;
    flex-direction: column;
    gap: 4px;
    min-width: 0;
}

.video-title {
    font-size: 16px;
    font-weight: 600;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
    max-width: 65vw;
}

.status-pill {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: rgba(255,255,255,0.78);
}

.status-dot {
    width: 8px;
    height: 8px;
    border-radius: 50%;
    background: #929297;
}

.status-dot.connected {
    background: #c9c9cc;
    box-shadow: 0 0 8px rgba(76, 175, 80, 0.7);
}

.top-actions {
    display: flex;
    align-items: center;
    gap: 10px;
}

.center-controls {
    position: relative;
    z-index: 3;
    display: flex;
    align-items: center;
    gap: 20px;
}

.overlay {
    left: 0; right: 0; bottom: 0;
    padding: 26px clamp(18px, 7vw, 110px) max(26px, env(safe-area-inset-bottom));
    background: linear-gradient(to top, rgba(0,0,0,0.76) 0%, rgba(0,0,0,0.36) 65%, transparent 100%);
    display: flex;
    flex-direction: column;
    gap: 18px;
}

.icon-btn {
    border: 1px solid var(--border);
    background: var(--surface);
    backdrop-filter: blur(14px);
    -webkit-backdrop-filter: blur(14px);
    color: #fff;
    border-radius: 50%;
    display: flex;
    align-items: center;
    justify-content: center;
    cursor: pointer;
    transition: transform 0.15s ease, background 0.15s ease;
    padding: 0;
}

.icon-btn:hover { background: rgba(40, 44, 60, 0.85); }
.icon-btn:active { transform: scale(0.92); }
.icon-btn svg { fill: #fff; }

.icon-btn.mini { width: 40px; height: 40px; }
.icon-btn.mini svg { width: 20px; height: 20px; }

.icon-btn.small { width: 54px; height: 54px; }
.icon-btn.small svg { width: 26px; height: 26px; }

.icon-btn.play {
    width: 78px; height: 78px;
    background: var(--surface-strong);
    box-shadow: 0 0 0 1px rgba(255,255,255,0.14), 0 8px 24px var(--accent-glow);
}

.icon-btn.play svg { width: 36px; height: 36px; }

.pill-btn {
    border: 1px solid var(--border);
    background: var(--surface);
    backdrop-filter: blur(12px);
    color: #fff;
    border-radius: 999px;
    padding: 7px 13px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    transition: background 0.15s ease;
}

.pill-btn.active {
    border-color: var(--accent);
    color: var(--accent);
}

.seek-row {
    display: flex;
    align-items: center;
}

.seek-wrap {
    flex: 1;
    position: relative;
    height: 18px;
    display: flex;
    align-items: center;
}

.controls-footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 18px;
}

.time { flex: 1; text-align: center; font-size: 17px; font-weight: 600; font-variant-numeric: tabular-nums; color: rgba(255,255,255,0.94); white-space: nowrap; }
.time .duration { color: rgba(255,255,255,0.55); }
.tool-row { display: flex; align-items: center; justify-content: flex-end; gap: clamp(4px, 1vw, 15px); }
.tool-btn { width: 48px; height: 48px; border-radius: 15px; background: transparent; border: 1px solid transparent; color: rgba(255,255,255,0.9); }
.tool-btn svg { width: 25px; height: 25px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; }
.tool-btn.active { background: rgba(255,255,255,0.12); border-color: var(--border); color: var(--accent); }
.playback-controls { display: flex; align-items: center; gap: clamp(8px, 1.4vw, 22px); }
.playback-controls .icon-btn { background: transparent; border: 0; backdrop-filter: none; }
.playback-controls .icon-btn.play { background: var(--surface); border: 1px solid var(--border); backdrop-filter: blur(18px); }

.volume-group {
    display: flex;
    align-items: center;
    gap: 8px;
}

.volume-slider {
    width: 90px !important;
}

input[type="range"] {
    -webkit-appearance: none;
    appearance: none;
    width: 100%;
    height: 4px;
    border-radius: 2px;
    background: rgba(255,255,255,0.28);
    outline: none;
    cursor: pointer;
}

#seek { height: 2px; border-radius: 2px; background: linear-gradient(to right, var(--accent) 0%, var(--accent) var(--seek-progress, 0%), rgba(255,255,255,0.38) var(--seek-progress, 0%), rgba(255,255,255,0.38) 100%); }
#seek::-webkit-slider-thumb { width: 0; height: 0; opacity: 0; box-shadow: none; }
#seek::-moz-range-thumb { width: 0; height: 0; border: 0; opacity: 0; }
#seek::-moz-range-track { height: 2px; background: transparent; }
.seek-wrap { overflow: visible; }
.side-panel { position: absolute; z-index: 6; top: 88px; right: 22px; bottom: 112px; width: min(340px, calc(100vw - 32px)); padding: 20px; overflow-y: auto; border: 1px solid var(--border); border-radius: 22px; background: rgba(17,17,20,0.68); backdrop-filter: blur(28px) saturate(125%); -webkit-backdrop-filter: blur(28px) saturate(125%); box-shadow: 0 20px 65px rgba(0,0,0,0.45); transform: translateX(22px); opacity: 0; pointer-events: none; transition: transform .24s ease, opacity .24s ease; }
.side-panel.visible { transform: translateX(0); opacity: 1; pointer-events: auto; }
.panel-heading { display: flex; justify-content: space-between; align-items: center; margin-bottom: 18px; letter-spacing: .12em; font-size: 12px; color: rgba(255,255,255,.62); }
.panel-heading button { border: 0; color: #fff; background: transparent; font-size: 22px; }
.panel-control { display: block; width: 100%; margin: 15px 0; color: #fff; font-size: 13px; }
.panel-control span { display: flex; justify-content: space-between; margin-bottom: 8px; color: rgba(255,255,255,.76); }
.panel-control input[type=range] { height: 3px; }
.panel-control input[type=color] { display: block; width: 100%; height: 38px; margin-top: 8px; border: 1px solid var(--border); border-radius: 10px; background: var(--surface); }
.track-option { width: 100%; padding: 12px; border: 1px solid var(--border); border-radius: 12px; background: rgba(255,255,255,.06); color: #fff; text-align: left; margin: 5px 0; }
.track-option.active { border-color: rgba(255,255,255,.7); background: rgba(255,255,255,.14); }
.toast { position:absolute; z-index:7; left:50%; bottom:130px; transform:translateX(-50%); padding:12px 18px; border:1px solid var(--border); border-radius:999px; background:var(--surface-strong); backdrop-filter:blur(16px); color:#fff; opacity:0; transition:opacity .2s ease; pointer-events:none; }
.toast.visible { opacity:1; }

input[type="range"]::-webkit-slider-thumb {
    -webkit-appearance: none;
    appearance: none;
    width: 14px; height: 14px;
    border-radius: 50%;
    background: var(--accent);
    box-shadow: 0 0 8px var(--accent-glow);
    cursor: pointer;
}

.center-banner {
    position: absolute;
    z-index: 5;
    top: 50%; left: 50%;
    transform: translate(-50%, -50%);
    background: var(--surface-strong);
    border: 1px solid var(--border);
    backdrop-filter: blur(18px);
    border-radius: 18px;
    padding: 22px 26px;
    text-align: center;
    max-width: 90vw;
    width: 400px;
    box-shadow: 0 16px 48px rgba(0,0,0,0.7);
}

.center-banner h3 {
    margin: 0 0 8px;
    font-size: 18px;
}

.center-banner p {
    margin: 0 0 16px;
    font-size: 14px;
    color: rgba(255,255,255,0.75);
    line-height: 1.45;
}

.cta-btn {
    background: var(--accent);
    color: #05131a;
    border: none;
    border-radius: 999px;
    padding: 11px 22px;
    font-size: 14px;
    font-weight: 700;
    cursor: pointer;
    text-decoration: none;
    display: inline-block;
    margin: 4px;
}

.secondary-btn {
    background: rgba(255,255,255,0.12);
    color: #fff;
    border: 1px solid var(--border);
    border-radius: 999px;
    padding: 10px 18px;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    text-decoration: none;
    display: inline-block;
    margin: 4px;
}

.speed-pill {
    position: absolute;
    z-index: 4;
    top: 24px;
    left: 50%;
    transform: translateX(-50%);
    background: var(--surface-strong);
    border: 1px solid rgba(78, 203, 255, 0.45);
    border-radius: 999px;
    padding: 8px 16px;
    font-size: 13px;
    font-weight: 700;
    color: #fff;
    display: none;
    align-items: center;
    gap: 6px;
    pointer-events: none;
}

.spinner {
    position: absolute;
    z-index: 4;
    top: 50%; left: 50%;
    transform: translate(-50%, -50%);
    width: 44px; height: 44px;
    border: 3px solid rgba(255,255,255,0.2);
    border-top-color: var(--accent);
    border-radius: 50%;
    animation: spin 0.8s linear infinite;
    display: none;
}

@keyframes spin {
    to { transform: translate(-50%, -50%) rotate(360deg); }
}

@media (max-width: 600px) {
    .top-row { padding: 14px 14px; }
    .overlay { padding: 20px 14px max(20px, env(safe-area-inset-bottom)); gap: 10px; }
    .controls-footer { flex-wrap: wrap; justify-content: center; gap: 8px; }
    .playback-controls { width: 100%; justify-content: center; order: 1; }
    .time { order: 0; flex-basis: 100%; font-size: 14px; }
    .tool-row { width: 100%; justify-content: space-around; order: 2; }
    .tool-btn { width: 40px; height: 40px; }
    .side-panel { top: 70px; right: 10px; bottom: 150px; }
    .volume-slider { width: 64px !important; }
}
</style>
</head>
<body>

<div class="player" id="player">
    <video id="video" preload="metadata" playsinline crossorigin="anonymous">
        <source id="videoSource">
    </video>

    <div class="tap-layer" id="tapLayer"></div>
    <div class="speed-pill" id="speedPill">2x Speed &raquo;</div>
    <div class="spinner" id="spinner"></div>

    <div class="top-row" id="topRow">
        <div class="title-block">
            <div class="video-title" id="videoTitle">Zevio</div>
            <div class="status-pill">
                <span class="status-dot" id="statusDot"></span>
                <span id="statusText">Connecting...</span>
            </div>
        </div>
        <div class="top-actions">
            <button class="pill-btn" id="speedBtn" style="display:none">1.0x</button>
            <button class="icon-btn mini" onclick="toggleFullscreen()" title="Fullscreen (F)">
                <svg viewBox="0 0 24 24"><path d="M4 9V4h5v2H6v3H4zm10-5h5v5h-2V6h-3V4zM4 15h2v3h3v2H4v-5zm14 3v-3h2v5h-5v-2h3z"/></svg>
            </button>
        </div>
    </div>

    <div class="overlay" id="overlay">
        <div class="seek-row">
            <div class="seek-wrap">
                <input id="seek" type="range" min="0" value="0" step="100" oninput="previewSeek()" onchange="performSeek()">
            </div>
        </div>
        <div class="controls-footer">
            <div class="playback-controls center-controls" id="centerControls">
                <button class="icon-btn small" onclick="skip(-10)" title="Rewind 10s (J)">
                    <svg viewBox="0 0 24 24"><path d="M12 5V1L7 6l5 5V7c3.31 0 6 2.69 6 6s-2.69 6-6 6-6-2.69-6-6H4c0 4.42 3.58 8 8 8s8-3.58 8-8-3.58-8-8-8z"/><text x="12" y="16" font-size="6.5" font-weight="bold" text-anchor="middle" fill="#fff">10</text></svg>
                </button>
                <button class="icon-btn play" onclick="togglePlay()" title="Play/Pause (Space)">
                    <svg id="playIcon" viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>
                    <svg id="pauseIcon" viewBox="0 0 24 24" style="display:none"><path d="M6 5h4v14H6zM14 5h4v14h-4z"/></svg>
                </button>
                <button class="icon-btn small" onclick="skip(10)" title="Forward 10s (L)">
                    <svg viewBox="0 0 24 24"><path d="M12 5V1l5 5-5 5V7c-3.31 0-6 2.69-6 6s2.69 6 6 6 6-2.69 6-6h2c0 4.42-3.58 8-8 8s-8-3.58-8-8 3.58-8 8-8z"/><text x="12" y="16" font-size="6.5" font-weight="bold" text-anchor="middle" fill="#fff">10</text></svg>
                </button>
            </div>
            <div class="time"><span id="current">0:00</span><span class="duration"> / <span id="duration">0:00</span></span></div>
            <div class="tool-row">
                <button class="icon-btn tool-btn" onclick="togglePanel('audioPanel')" title="Audio"><svg viewBox="0 0 24 24"><path d="M4 13v-2a8 8 0 0 1 16 0v2"/><path d="M4 12h3v7H5a2 2 0 0 1-2-2v-3a2 2 0 0 1 1-2zm16 0h-3v7h2a2 2 0 0 0 2-2v-3a2 2 0 0 0-1-2z"/></svg></button>
                <button class="icon-btn tool-btn" id="ccBtn" style="display:none" onclick="toggleSubtitles()" title="Subtitles"><svg viewBox="0 0 24 24"><path d="M3 5h18v14H3z"/><path d="M7 10h4m-4 4h3m4-4h3m-3 4h4"/></svg></button>
                <button class="icon-btn tool-btn" id="cropBtn" onclick="cycleCrop()" title="Crop"><svg viewBox="0 0 24 24"><path d="M7 3v14a1 1 0 0 0 1 1h13M3 7h14a1 1 0 0 1 1 1v13"/></svg></button>
                <button class="icon-btn tool-btn" id="lockBtn" onclick="toggleLock()" title="Lock controls"><svg viewBox="0 0 24 24"><rect x="4" y="10" width="16" height="11" rx="2"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/></svg></button>
                <button class="icon-btn tool-btn" onclick="openMiniPlayer()" title="Mini player"><svg viewBox="0 0 24 24"><rect x="3" y="4" width="18" height="16" rx="2"/><path d="M12 12h7v5h-7z"/></svg></button>
                <button class="icon-btn tool-btn" onclick="showCastStatus()" title="Cast status"><svg viewBox="0 0 24 24"><path d="M3 18v3h3a3 3 0 0 0-3-3zm0-5v3a5 5 0 0 1 5 5h3a8 8 0 0 0-8-8zm0-5v3a10 10 0 0 1 10 10h3A13 13 0 0 0 3 8zm18 12H14V4h7z"/></svg></button>
                <button class="icon-btn tool-btn" onclick="togglePanel('settingsPanel')" title="Settings"><svg viewBox="0 0 24 24"><path d="M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z"/><path d="m19.4 15 .1.1a1.7 1.7 0 0 1-2.4 2.4l-.1-.1a1.7 1.7 0 0 0-2.9 1.2v.2a1.7 1.7 0 0 1-3.4 0v-.2a1.7 1.7 0 0 0-2.9-1.2l-.1.1a1.7 1.7 0 0 1-2.4-2.4l.1-.1a1.7 1.7 0 0 0-1.2-2.9H4a1.7 1.7 0 0 1 0-3.4h.2a1.7 1.7 0 0 0 1.2-2.9l-.1-.1a1.7 1.7 0 0 1 2.4-2.4l.1.1a1.7 1.7 0 0 0 2.9-1.2V2a1.7 1.7 0 0 1 3.4 0v.2a1.7 1.7 0 0 0 2.9 1.2l.1-.1a1.7 1.7 0 0 1 2.4 2.4l-.1.1a1.7 1.7 0 0 0 1.2 2.9h.2a1.7 1.7 0 0 1 0 3.4h-.2a1.7 1.7 0 0 0-1.2 2.9z"/></svg></button>
            </div>
        </div>
    </div>

    <aside class="side-panel" id="audioPanel">
        <div class="panel-heading">AUDIO <button onclick="togglePanel('audioPanel')">×</button></div>
        <label class="panel-control"><span>Volume <b id="volumeValue">100%</b></span><input id="volumeSlider" type="range" min="0" max="1" step="0.02" value="1" oninput="setVolume(this.value)"></label>
        <button class="track-option" onclick="toggleMute()">Mute / unmute</button>
        <button class="track-option" onclick="startBrowserConversion()">Use server transcoding</button>
        <div id="audioTracks"><div class="panel-control">Audio track selection is controlled by the source stream.</div></div>
    </aside>
    <aside class="side-panel" id="settingsPanel">
        <div class="panel-heading">PLAYER SETTINGS <button onclick="togglePanel('settingsPanel')">×</button></div>
        <label class="panel-control"><span>Subtitle size <b id="subtitleSizeValue">100%</b></span><input type="range" min="50" max="200" value="100" oninput="setSubtitleSize(this.value)"></label>
        <label class="panel-control"><span>Subtitle text colour</span><input type="color" value="#ffffff" oninput="setSubtitleColor(this.value)"></label>
        <label class="panel-control"><span>Subtitle stroke <b id="strokeValue">1 px</b></span><input type="range" min="0" max="4" value="1" oninput="setSubtitleStroke(this.value)"></label>
        <label class="panel-control"><span>Stroke colour</span><input type="color" value="#000000" oninput="setSubtitleStrokeColor(this.value)"></label>
        <label class="panel-control"><span>Brightness <b id="brightnessValue">100%</b></span><input type="range" min="50" max="150" value="100" oninput="setVideoFilter('brightness', this.value)"></label>
        <label class="panel-control"><span>Contrast <b id="contrastValue">100%</b></span><input type="range" min="50" max="150" value="100" oninput="setVideoFilter('contrast', this.value)"></label>
        <a class="secondary-btn" href="/video" download id="downloadLink">Direct Stream</a>
    </aside>
    <div class="toast" id="toast"></div>

    <div class="center-banner" id="autoplayBanner" style="display:none">
        <h3>Ready to Stream</h3>
        <p>Your browser requires a click to start synced video playback with audio.</p>
        <button class="cta-btn" onclick="unlockAndPlay()">Start Playback</button>
    </div>

    <div class="center-banner" id="errorBanner" style="display:none">
        <h3 id="errorTitle">Preparing browser playback</h3>
        <p id="errorDetail">Zevio can transcode unsupported media into a browser stream.</p>
        <button class="cta-btn" id="browserConvertBtn" onclick="startBrowserConversion()">Start server transcoding</button>
        <a class="secondary-btn" href="/video" target="_blank">Open original stream</a>
    </div>
</div>

<script>
const playerEl = document.getElementById("player");
const video = document.getElementById("video");
const seekBar = document.getElementById("seek");
const playIcon = document.getElementById("playIcon");
const pauseIcon = document.getElementById("pauseIcon");
const overlay = document.getElementById("overlay");
const topRow = document.getElementById("topRow");
const centerControls = document.getElementById("centerControls");
const tapLayer = document.getElementById("tapLayer");
const spinner = document.getElementById("spinner");
const statusDot = document.getElementById("statusDot");
const statusText = document.getElementById("statusText");
const videoTitle = document.getElementById("videoTitle");
const ccBtn = document.getElementById("ccBtn");
const speedBtn = document.getElementById("speedBtn");
const volSlider = document.getElementById("volumeSlider");
const volumeValue = document.getElementById("volumeValue");
const autoplayBanner = document.getElementById("autoplayBanner");
const errorBanner = document.getElementById("errorBanner");
const speedPill = document.getElementById("speedPill");
const durationLabel = document.getElementById("duration");
const audioTracksEl = document.getElementById("audioTracks");
const cropBtn = document.getElementById("cropBtn");
const lockBtn = document.getElementById("lockBtn");
const toast = document.getElementById("toast");

const SPEEDS = [0.5, 0.75, 1.0, 1.25, 1.5, 2.0];
let isSeeking = false;
let lastLocalActionMs = 0;
let hideTimer = null;
let holdTimer = null;
let isHold2x = false;
let rateBeforeHold = 1.0;
let suppressNextClick = false;
let ws = null;
let latestState = { playing: false, time: 0, duration: 0, rate: 1.0, hasSubtitle: false };
let subtitlesEnabled = true;
let subtitleTrackAdded = false;
let userInteracted = false;
let browserInfoPoll = null;
let activeMediaInfo = null;
let browserConversionStarted = false;
let browserConversionFinished = false;
let serverTranscodedPlayback = false;
let hlsPlayer = null;
let hlsLoadPromise = null;
let lastAudioDecodedBytes = 0;
let audioSilenceCheckStartedAt = 0;
let cropMode = 0;
let controlsLocked = false;
let toastTimer = null;
const cropModes = ["contain", "cover", "fill"];
const cueStyle = document.createElement("style");
document.head.appendChild(cueStyle);

// Restore local browser volume
const savedVol = localStorage.getItem("castplayer_vol");
if (savedVol !== null) {
    const v = parseFloat(savedVol);
    if (!isNaN(v)) {
        video.volume = v;
        volSlider.value = v;
    }
}
updateVolumeIcons();

async function fetchMediaInfo() {
    try {
        const res = await fetch("/api/info");
        if (!res.ok) return;
        const info = await res.json();
        activeMediaInfo = info;
        if (info.title) {
            videoTitle.innerText = info.title;
            document.title = info.title + " - Zevio";
        }
        // Browser-incompatible sources are transcoded by the phone into HLS.
        // Browser-compatible sources continue to use the original byte-range stream.
        const browserUrl = info.browserStreamUrl || info.streamUrl || "/video";
        if (browserUrl) {
            const srcEl = document.getElementById("videoSource");
            if (srcEl.src !== new URL(browserUrl, window.location.href).href) {
                srcEl.src = browserUrl;
                video.load();
            }
            if (browserInfoPoll) clearTimeout(browserInfoPoll);
            browserInfoPoll = null;
        }
        if (info.hasSubtitle) {
            ensureSubtitleTrack();
        }
    } catch (e) {
        console.warn("Info fetch failed", e);
    }
}

function setConversionMessage(title, detail, showAction = false) {
    document.getElementById("errorTitle").innerText = title;
    document.getElementById("errorDetail").innerText = detail;
    document.getElementById("browserConvertBtn").style.display = showAction ? "inline-block" : "none";
    errorBanner.style.display = "block";
}

async function startBrowserConversion() {
    if (browserConversionStarted || browserConversionFinished) return;
    browserConversionStarted = true;
    document.getElementById("browserConvertBtn").style.display = "none";
    spinner.style.display = "block";
    setConversionMessage("Preparing browser stream", "Zevio is converting the source into short HLS segments on the phone. The whole video is not loaded into memory.");
    try {
        if (!window.Hls && !hlsLoadPromise) {
            hlsLoadPromise = new Promise((resolve, reject) => {
                const script = document.createElement("script");
                script.src = "https://cdn.jsdelivr.net/npm/hls.js@1.5.17/dist/hls.min.js";
                script.onload = resolve;
                script.onerror = () => reject(new Error("Could not load the HLS browser player."));
                document.head.appendChild(script);
            });
        }
        if (hlsLoadPromise) await hlsLoadPromise;
        const sourceUrl = "/browser/playlist.m3u8";
        serverTranscodedPlayback = true;
        const nativeHls = !!video.canPlayType("application/vnd.apple.mpegurl");
        if (nativeHls) {
            video.src = sourceUrl;
        } else if (window.Hls && window.Hls.isSupported()) {
            if (hlsPlayer) hlsPlayer.destroy();
            hlsPlayer = new Hls({ enableWorker: true, lowLatencyMode: false, maxBufferLength: 30, backBufferLength: 60 });
            hlsPlayer.on(Hls.Events.ERROR, (_, data) => {
                console.error("Zevio HLS error", {
                    type: data.type,
                    details: data.details,
                    fatal: data.fatal,
                    reason: data.reason,
                    responseCode: data.response && data.response.code,
                    url: data.url
                });
                if (data.fatal) {
                    const status = data.response && data.response.code ? " HTTP " + data.response.code + "." : "";
                    setConversionMessage("Server stream failed", "HLS " + (data.details || data.type || "playback error") + status + (data.reason ? " " + data.reason : " Check Android LibVLC logs for the transcoder error."), true);
                }
            });
            hlsPlayer.loadSource(sourceUrl);
            hlsPlayer.attachMedia(video);
        } else {
            throw new Error("This browser does not support HLS playback.");
        }
        video.addEventListener("loadedmetadata", function resumeHlsPlayback() {
            video.removeEventListener("loadedmetadata", resumeHlsPlayback);
            const resumeAt = (latestState.time || 0) / 1000;
            if (resumeAt > 0 && Number.isFinite(video.duration) && resumeAt < video.duration) video.currentTime = resumeAt;
            if (latestState.playing || !video.paused) video.play().catch(() => {});
        });
        if (nativeHls) video.load();
        browserConversionFinished = true;
        spinner.style.display = "none";
        errorBanner.style.display = "none";
    } catch (error) {
        spinner.style.display = "none";
        browserConversionStarted = false;
        setConversionMessage(
            "Server conversion could not start",
            (error && error.message ? error.message : "Unknown conversion error") + " Make sure Zevio is running and the browser is opened with http://.",
            true
        );
    }
}

function ensureSubtitleTrack() {
    ccBtn.style.display = "inline-block";
    if (!subtitleTrackAdded) {
        subtitleTrackAdded = true;
        const track = document.createElement("track");
        track.kind = "subtitles";
        track.label = "Subtitles";
        track.srclang = "en";
        track.src = "/subtitle?t=" + Date.now();
        track.default = true;
        video.appendChild(track);
        setTimeout(() => {
            if (video.textTracks && video.textTracks.length > 0) {
                video.textTracks[0].mode = subtitlesEnabled ? "showing" : "hidden";
            }
        }, 250);
    }
    ccBtn.classList.toggle("active", subtitlesEnabled);
}

function toggleSubtitles() {
    subtitlesEnabled = !subtitlesEnabled;
    if (video.textTracks && video.textTracks.length > 0) {
        for (let i = 0; i < video.textTracks.length; i++) {
            video.textTracks[i].mode = subtitlesEnabled ? "showing" : "hidden";
        }
    }
    ccBtn.classList.toggle("active", subtitlesEnabled);
    showControls();
}

function togglePanel(panelId) {
    const panel = document.getElementById(panelId);
    const opening = !panel.classList.contains("visible");
    document.querySelectorAll(".side-panel").forEach(item => item.classList.remove("visible"));
    if (opening) panel.classList.add("visible");
    showControls();
}

function cycleCrop() {
    cropMode = (cropMode + 1) % cropModes.length;
    video.style.objectFit = cropModes[cropMode];
    cropBtn.classList.toggle("active", cropMode !== 0);
    showToast("Video fit · " + cropModes[cropMode]);
}

function toggleLock() {
    controlsLocked = !controlsLocked;
    lockBtn.classList.toggle("active", controlsLocked);
    showToast(controlsLocked ? "Controls locked · tap lock to unlock" : "Controls unlocked");
    showControls();
}

async function openMiniPlayer() {
    try {
        if (document.pictureInPictureElement) await document.exitPictureInPicture();
        else if (document.pictureInPictureEnabled && !video.disablePictureInPicture) await video.requestPictureInPicture();
        else showToast("Mini player is not supported by this browser");
    } catch (e) {
        showToast("Could not open mini player");
    }
    showControls();
}

function showCastStatus() {
    showToast("This browser is receiving the Zevio stream");
}

function showToast(message) {
    toast.innerText = message;
    toast.classList.add("visible");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove("visible"), 1800);
}

function refreshAudioTracks() {
    const tracks = video.audioTracks;
    if (!tracks || tracks.length === 0) {
        audioTracksEl.innerHTML = '<div class="panel-control">Audio track selection is controlled by the source stream.</div>';
        return;
    }
    audioTracksEl.innerHTML = "";
    for (let i = 0; i < tracks.length; i++) {
        const track = tracks[i];
        const button = document.createElement("button");
        button.className = "track-option" + (track.enabled ? " active" : "");
        button.textContent = track.label || track.language || ("Audio " + (i + 1));
        button.onclick = () => {
            for (let j = 0; j < tracks.length; j++) tracks[j].enabled = j === i;
            refreshAudioTracks();
        };
        audioTracksEl.appendChild(button);
    }
}

function setSubtitleSize(value) {
    document.getElementById("subtitleSizeValue").innerText = value + "%";
    applyCueStyle();
}

function setSubtitleColor(value) { applyCueStyle(value); }

function setSubtitleStroke(value) {
    document.getElementById("strokeValue").innerText = value + " px";
    applyCueStyle();
}

function setSubtitleStrokeColor(value) { applyCueStyle(undefined, value); }

function applyCueStyle(color, strokeColor) {
    const size = document.querySelector('#settingsPanel input[type="range"]').value;
    const textColor = color || document.querySelector('#settingsPanel input[type="color"]').value;
    const outline = parseInt(document.getElementById("strokeValue").innerText, 10) || 0;
    const edge = strokeColor || document.querySelectorAll('#settingsPanel input[type="color"]')[1].value;
    const shadows = [];
    if (outline > 0) {
        for (let angle = 0; angle < 360; angle += 45) {
            const rad = angle * Math.PI / 180;
            shadows.push(`${'$'}{Math.cos(rad) * outline}px ${'$'}{Math.sin(rad) * outline}px 0 ${'$'}{edge}`);
        }
    }
    cueStyle.textContent = `video::cue { color:${'$'}{textColor}; font-size:${'$'}{size}%; text-shadow:${'$'}{shadows.length ? shadows.join(',') : 'none'}; }`;
}

function setVideoFilter(kind, value) {
    const amount = Number(value) / 100;
    playerEl.style.setProperty(`--video-${'$'}{kind}`, String(amount));
    document.getElementById(kind + "Value").innerText = value + "%";
}

function connectWebSocket() {
    const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    ws = new WebSocket(protocol + "//" + window.location.host);

    ws.onopen = () => {
        statusDot.classList.add("connected");
        statusText.innerText = "Synced with Phone";
    };

    ws.onmessage = (event) => {
        let state;
        try {
            state = JSON.parse(event.data);
        } catch (e) {
            return;
        }
        latestState = state;

        if (state.title) {
            videoTitle.innerText = state.title;
        }
        if (state.hasSubtitle) {
            ensureSubtitleTrack();
        }

        // In server-transcoded mode, HLS playback is timed by the browser.
        // The hidden phone player may be paused or unable to render video; its
        // state must not pause or seek the continuous HLS stream.
        if (serverTranscodedPlayback) {
            const duration = Number.isFinite(video.duration) ? video.duration * 1000 : 0;
            updateUI(video.currentTime * 1000, duration, !video.paused);
            return;
        }

        const effectiveDuration = (state.duration && state.duration > 0)
            ? state.duration
            : ((video.duration && !isNaN(video.duration)) ? video.duration * 1000 : 0);

        if (effectiveDuration > 0) {
            seekBar.max = effectiveDuration;
        }

        if (state.rate && Math.abs(video.playbackRate - state.rate) > 0.05) {
            video.playbackRate = state.rate;
            speedBtn.innerText = state.rate.toFixed(state.rate % 1 === 0 ? 1 : 2) + "x";
        }

        const targetTimeSec = (state.time || 0) / 1000;
        const drift = Math.abs(video.currentTime - targetTimeSec);
        const recentlyActed = (Date.now() - lastLocalActionMs) < 900;

        if (!isSeeking && (!recentlyActed || state.forceSync)) {
            if (state.forceSync ? drift > 0.35 : drift > 1.6) {
                if (video.readyState >= 1) {
                    video.currentTime = targetTimeSec;
                }
            }
        }

        if (state.playing && video.paused) {
            video.play().then(() => {
                autoplayBanner.style.display = "none";
            }).catch((err) => {
                if (err && err.name === "NotAllowedError" && !userInteracted) {
                    autoplayBanner.style.display = "block";
                }
            });
        } else if (!state.playing && !video.paused) {
            video.pause();
        }

        updateUI(
            isSeeking ? Number(seekBar.value) : (state.time || video.currentTime * 1000),
            effectiveDuration,
            state.playing
        );
    };

    ws.onerror = () => {
        statusDot.classList.remove("connected");
        statusText.innerText = "Connection error";
    };

    ws.onclose = () => {
        statusDot.classList.remove("connected");
        statusText.innerText = "Reconnecting...";
        setTimeout(connectWebSocket, 2000);
    };
}

function safeSend(message) {
    if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(message);
    }
}

function unlockAndPlay() {
    userInteracted = true;
    autoplayBanner.style.display = "none";
    if (latestState.time > 0 && video.readyState >= 1) {
        video.currentTime = latestState.time / 1000;
    }
    video.play().catch(() => {});
    if (!latestState.playing) {
        safeSend("play");
    }
    showControls();
}

function togglePlay() {
    userInteracted = true;
    autoplayBanner.style.display = "none";
    lastLocalActionMs = Date.now();
    if (latestState.playing && !video.paused) {
        video.pause();
        safeSend("pause");
    } else if (!latestState.playing && video.paused) {
        video.play().catch(() => {});
        safeSend("play");
    } else if (video.paused) {
        video.play().catch(() => {});
        safeSend("play");
    } else {
        video.pause();
        safeSend("pause");
    }
    showControls();
}

function skip(seconds) {
    userInteracted = true;
    lastLocalActionMs = Date.now();
    const baseSec = video.readyState >= 1 ? video.currentTime : (latestState.time / 1000);
    const maxSec = (video.duration && !isNaN(video.duration)) ? video.duration : (seekBar.max / 1000 || 999999);
    const targetSec = Math.max(0, Math.min(maxSec, baseSec + seconds));
    if (video.readyState >= 1) {
        video.currentTime = targetSec;
    }
    const targetMs = Math.round(targetSec * 1000);
    seekBar.value = targetMs;
    safeSend("seek:" + targetMs);
    showControls();
}

function previewSeek() {
    isSeeking = true;
    const val = Number(seekBar.value);
    const maxVal = Number(seekBar.max) || 0;
    document.getElementById("current").innerText = formatTime(val);
    durationLabel.innerText = formatTime(maxVal);
    showControls();
}

function performSeek() {
    userInteracted = true;
    lastLocalActionMs = Date.now();
    const targetMs = Math.round(Number(seekBar.value));
    if (video.readyState >= 1) {
        video.currentTime = targetMs / 1000;
    }
    safeSend("seek:" + targetMs);
    setTimeout(() => { isSeeking = false; }, 350);
    showControls();
}

function cycleSpeed() {
    const current = video.playbackRate || 1.0;
    const idx = SPEEDS.findIndex(s => Math.abs(s - current) < 0.05);
    const next = SPEEDS[(idx + 1) % SPEEDS.length];
    video.playbackRate = next;
    speedBtn.innerText = next.toFixed(next % 1 === 0 ? 1 : 2) + "x";
    safeSend("rate:" + next);
    showControls();
}

function setVolume(val) {
    const v = parseFloat(val);
    video.muted = v === 0;
    video.volume = v;
    localStorage.setItem("castplayer_vol", String(v));
    updateVolumeIcons();
    showControls();
}

function toggleMute() {
    video.muted = !video.muted;
    if (!video.muted && video.volume === 0) {
        video.volume = 0.7;
        volSlider.value = 0.7;
    }
    updateVolumeIcons();
    showControls();
}

function updateVolumeIcons() {
    if (volSlider) volSlider.value = String(video.muted ? 0 : video.volume);
    if (volumeValue) volumeValue.innerText = Math.round((video.muted ? 0 : video.volume) * 100) + "%";
}

function updateUI(currentTimeMs, durationMs, isPlaying) {
    playIcon.style.display = isPlaying ? "none" : "block";
    pauseIcon.style.display = isPlaying ? "block" : "none";

    if (!isSeeking && currentTimeMs >= 0) {
        seekBar.value = currentTimeMs;
    }
    const progress = durationMs > 0 ? Math.max(0, Math.min(100, currentTimeMs / durationMs * 100)) : 0;
    seekBar.style.setProperty("--seek-progress", progress + "%");
    document.getElementById("current").innerText = formatTime(currentTimeMs);
    durationLabel.innerText = formatTime(durationMs);
}

function formatTime(ms) {
    if (!ms || ms < 0 || isNaN(ms)) return "0:00";
    const totalSeconds = Math.floor(ms / 1000);
    const hours = Math.floor(totalSeconds / 3600);
    const minutes = Math.floor((totalSeconds % 3600) / 60);
    const seconds = totalSeconds % 60;
    if (hours > 0) {
        return hours + ":" + String(minutes).padStart(2, "0") + ":" + String(seconds).padStart(2, "0");
    }
    return minutes + ":" + String(seconds).padStart(2, "0");
}

function showControls() {
    overlay.classList.remove("hidden");
    topRow.classList.remove("hidden");
    centerControls.classList.remove("hidden");
    playerEl.classList.remove("hide-cursor");
    clearTimeout(hideTimer);
    hideTimer = setTimeout(() => {
        if (!video.paused && !isSeeking) {
            overlay.classList.add("hidden");
            topRow.classList.add("hidden");
            centerControls.classList.add("hidden");
            playerEl.classList.add("hide-cursor");
        }
    }, 3000);
}

function hideControls() {
    clearTimeout(hideTimer);
    overlay.classList.add("hidden");
    topRow.classList.add("hidden");
    centerControls.classList.add("hidden");
    playerEl.classList.add("hide-cursor");
}

function toggleFullscreen() {
    if (!document.fullscreenElement) {
        playerEl.requestFullscreen?.();
    } else {
        document.exitFullscreen?.();
    }
    showControls();
}

function copyStreamUrl() {
    const streamUrl = window.location.origin + "/video";
    if (navigator.clipboard) {
        navigator.clipboard.writeText(streamUrl).then(() => {
            alert("Copied stream URL: " + streamUrl);
        }).catch(() => {
            prompt("Stream URL for VLC:", streamUrl);
        });
    } else {
        prompt("Stream URL for VLC:", streamUrl);
    }
}

function startHold2x() {
    if (video.paused || isHold2x) return;
    isHold2x = true;
    suppressNextClick = true;
    rateBeforeHold = video.playbackRate || 1.0;
    video.playbackRate = 2.0;
    speedBtn.innerText = "2.0x";
    speedPill.style.display = "inline-flex";
    safeSend("rate:2");
}

function stopHold2x() {
    clearTimeout(holdTimer);
    if (!isHold2x) return;
    isHold2x = false;
    video.playbackRate = rateBeforeHold;
    speedBtn.innerText = rateBeforeHold.toFixed(rateBeforeHold % 1 === 0 ? 1 : 2) + "x";
    speedPill.style.display = "none";
    safeSend("rate:" + rateBeforeHold);
}

tapLayer.addEventListener("pointerdown", (e) => {
    if (e.button && e.button !== 0) return;
    clearTimeout(holdTimer);
    holdTimer = setTimeout(startHold2x, 320);
});

tapLayer.addEventListener("pointerup", stopHold2x);
tapLayer.addEventListener("pointercancel", stopHold2x);
tapLayer.addEventListener("pointerleave", stopHold2x);

tapLayer.addEventListener("click", () => {
    userInteracted = true;
    if (suppressNextClick) {
        suppressNextClick = false;
        return;
    }
    if (overlay.classList.contains("hidden")) {
        showControls();
    } else {
        hideControls();
    }
});

tapLayer.addEventListener("dblclick", () => {
    toggleFullscreen();
});

playerEl.addEventListener("mousemove", showControls);

video.addEventListener("waiting", () => { spinner.style.display = "block"; });
video.addEventListener("playing", () => {
    spinner.style.display = "none";
    errorBanner.style.display = "none";
    autoplayBanner.style.display = "none";
});
video.addEventListener("canplay", () => {
    spinner.style.display = "none";
    audioSilenceCheckStartedAt = video.currentTime;
    lastAudioDecodedBytes = Number(video.webkitAudioDecodedByteCount || 0);
});
video.addEventListener("timeupdate", () => {
    if (!isSeeking && video.duration && !isNaN(video.duration)) {
        const curMs = video.currentTime * 1000;
        const durMs = Math.max(Number(seekBar.max) || 0, video.duration * 1000);
        seekBar.max = durMs;
        updateUI(curMs, durMs, !video.paused);
    }
    // If video advances but Chrome decodes no audio, switch to server HLS.
    const decodedBytes = Number(video.webkitAudioDecodedByteCount);
    if (!browserConversionFinished && !browserConversionStarted &&
        Number.isFinite(decodedBytes) && video.videoWidth > 0 &&
        video.currentTime - audioSilenceCheckStartedAt >= 4 &&
        decodedBytes <= lastAudioDecodedBytes) {
        startBrowserConversion();
    } else if (Number.isFinite(decodedBytes) && decodedBytes > lastAudioDecodedBytes) {
        lastAudioDecodedBytes = decodedBytes;
    }
});
video.addEventListener("loadedmetadata", refreshAudioTracks);
video.addEventListener("error", () => {
    spinner.style.display = "none";
    const mediaError = video.error;
    console.error("Zevio video element error", mediaError ? { code: mediaError.code, message: mediaError.message, src: video.currentSrc } : { src: video.currentSrc });
    if (!browserConversionFinished && !browserConversionStarted) {
        startBrowserConversion();
        return;
    }
    if (browserConversionFinished) {
        const code = mediaError ? " (media error " + mediaError.code + (mediaError.message ? ": " + mediaError.message : "") + ")" : "";
        setConversionMessage("Browser playback failed", "The HLS player or browser decoder rejected the server stream" + code + ". Check the HLS error details in DevTools Console and the Zevio LibVLC logs.", true);
        return;
    }
    setConversionMessage(
        "Browser playback failed",
        "The server generated stream could not be decoded by this browser. Try the VLC link from the Zevio cast screen.",
        false
    );
});

document.addEventListener("keydown", (e) => {
    if (e.target.tagName === "INPUT" && e.target.type !== "range") return;
    switch (e.key.toLowerCase()) {
        case " ":
        case "k":
            e.preventDefault();
            togglePlay();
            break;
        case "arrowleft":
        case "j":
            e.preventDefault();
            skip(-10);
            break;
        case "arrowright":
        case "l":
            e.preventDefault();
            skip(10);
            break;
        case "arrowup":
            e.preventDefault();
            setVolume(Math.min(1, video.volume + 0.1));
            volSlider.value = video.volume;
            break;
        case "arrowdown":
            e.preventDefault();
            setVolume(Math.max(0, video.volume - 0.1));
            volSlider.value = video.volume;
            break;
        case "f":
            e.preventDefault();
            toggleFullscreen();
            break;
        case "m":
            e.preventDefault();
            toggleMute();
            break;
        case "c":
            if (subtitleTrackAdded) {
                e.preventDefault();
                toggleSubtitles();
            }
            break;
    }
});

showControls();
fetchMediaInfo();
connectWebSocket();
</script>
</body>
</html>
""".trimIndent()
}
