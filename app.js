import { FilesetResolver, HandLandmarker } from 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14';

const $ = id => document.getElementById(id);
const video = $('video');
const canvas = $('overlay');
const ctx = canvas.getContext('2d');
const cursor = $('cursor');

let stream = null;
let landmarker = null;
let running = false;
let lastVideoTime = -1;
let lastX = null;
let lastSwipeAt = 0;
let pinchLatched = false;
let lastSelectAt = 0;
let lastGesture = '';
let gestureSince = 0;

const setStatus = (live, text) => {
  $('statusDot').parentElement.classList.toggle('live', live);
  $('statusText').textContent = text;
};

function showMessage(message) {
  $('notice').textContent = message;
}

async function loadHandTracker() {
  const vision = await FilesetResolver.forVisionTasks(
    'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.14/wasm'
  );
  return HandLandmarker.createFromOptions(vision, {
    baseOptions: {
      modelAssetPath: 'https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task',
      delegate: 'CPU'
    },
    runningMode: 'VIDEO',
    numHands: 1,
    minHandDetectionConfidence: 0.5,
    minHandPresenceConfidence: 0.5,
    minTrackingConfidence: 0.5
  });
}

async function start() {
  const btn = $('startBtn');
  btn.disabled = true;
  btn.textContent = 'CONNECTING CAMERA…';

  if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
    btn.disabled = false;
    btn.textContent = 'RETRY CAMERA';
    setStatus(false, 'CAMERA UNAVAILABLE');
    showMessage('Open the HTTPS site directly in the latest Google Chrome and allow camera permission.');
    return;
  }

  try {
    if (!stream) {
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          audio: false,
          video: { facingMode: { ideal: 'user' }, width: { ideal: 640 }, height: { ideal: 480 } }
        });
      } catch {
        stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: true });
      }
    }

    video.srcObject = stream;
    video.muted = true;
    video.playsInline = true;
    await video.play();
    $('placeholder').style.display = 'none';
    setStatus(true, 'CAMERA CONNECTED');
    $('gesture').textContent = 'Loading hand tracking…';
    $('trackingState').textContent = 'LOADING';
    btn.textContent = 'CAMERA CONNECTED';

    try {
      landmarker = await loadHandTracker();
      running = true;
      btn.textContent = 'CAMERA ACTIVE';
      setStatus(true, 'HAND TRACKING ACTIVE');
      $('trackingState').textContent = 'SCANNING';
      $('gesture').textContent = 'Show one hand';
      showMessage('Try pointing, opening your palm, making a fist, and pinching your thumb and index finger.');
      requestAnimationFrame(loop);
    } catch (error) {
      console.error('Hand tracking could not load:', error);
      btn.disabled = false;
      btn.textContent = 'RETRY HAND TRACKING';
      $('trackingState').textContent = 'TRACKER UNAVAILABLE';
      $('gesture').textContent = 'Camera is connected';
      setStatus(true, 'CAMERA ONLY');
      showMessage('Camera is connected, but the tracking model could not load. Check your internet connection and retry hand tracking.');
    }
  } catch (error) {
    console.error('Camera connection failed:', error);
    stream?.getTracks().forEach(track => track.stop());
    stream = null;
    btn.disabled = false;
    btn.textContent = 'RETRY CAMERA';
    setStatus(false, 'CAMERA ERROR');
    $('gesture').textContent = error.name === 'NotAllowedError' ? 'Camera permission blocked' : 'Could not connect';
    showMessage(error.name === 'NotAllowedError'
      ? 'Allow camera permission in Chrome site settings, reload, and retry.'
      : error.name === 'NotReadableError'
        ? 'The camera may be busy in another app. Close other camera apps and retry.'
        : 'Camera connection failed: ' + error.message);
  }
}

function classifyGesture(points) {
  const extended = [
    points[8].y < points[6].y,
    points[12].y < points[10].y,
    points[16].y < points[14].y,
    points[20].y < points[18].y
  ];
  const count = extended.filter(Boolean).length;
  const pinchDistance = Math.hypot(points[8].x - points[4].x, points[8].y - points[4].y);
  if (pinchDistance < 0.055) return 'PINCH / SELECT';
  if (count === 4) return 'OPEN PALM';
  if (count === 0) return 'CLOSED FIST';
  if (extended[0] && count === 1) return 'POINT / MOVE';
  if (count >= 2) return 'TWO-FINGER GESTURE';
  return 'HAND DETECTED';
}

function loop() {
  if (!running || !landmarker) return;

  if (video.readyState >= 2 && video.currentTime !== lastVideoTime) {
    lastVideoTime = video.currentTime;
    if (canvas.width !== video.videoWidth || canvas.height !== video.videoHeight) {
      canvas.width = video.videoWidth;
      canvas.height = video.videoHeight;
    }
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    try {
      const result = landmarker.detectForVideo(video, performance.now());
      if (result.landmarks?.length) {
        const points = result.landmarks[0];
        const tip = points[8];
        const thumb = points[4];
        const wrap = document.querySelector('.camera-wrap');
        const x = (1 - tip.x) * wrap.clientWidth;
        const y = tip.y * wrap.clientHeight;
        const gesture = classifyGesture(points);

        cursor.style.display = 'block';
        cursor.style.left = x + 'px';
        cursor.style.top = y + 'px';
        cursor.classList.toggle('pinching', gesture === 'PINCH / SELECT');

        if (gesture !== lastGesture) {
          lastGesture = gesture;
          gestureSince = Date.now();
        }
        $('gesture').textContent = gesture;
        $('handPill').textContent = 'HAND DETECTED';
        $('trackingState').textContent = 'TRACKING';
        $('cursorPos').textContent = Math.round(x) + ', ' + Math.round(y);
        $('confidence').textContent = 'HAND FOUND';
        drawLandmarks(points);

        if (gesture === 'OPEN PALM' && Date.now() - gestureSince > 350) {
          $('handPill').textContent = 'OPEN PALM';
        } else if (gesture === 'CLOSED FIST' && Date.now() - gestureSince > 350) {
          $('handPill').textContent = 'FIST DETECTED';
        }

        if (lastX !== null && Math.abs(x - lastX) > 90 && Date.now() - lastSwipeAt > 900) {
          $('gesture').textContent = x > lastX ? 'SWIPE RIGHT' : 'SWIPE LEFT';
          lastSwipeAt = Date.now();
        }
        lastX = x;

        if (gesture === 'PINCH / SELECT' && !pinchLatched && Date.now() - lastSelectAt > 700) {
          selectTile(x);
          lastSelectAt = Date.now();
        }
        pinchLatched = gesture === 'PINCH / SELECT';
      } else {
        cursor.style.display = 'none';
        $('gesture').textContent = 'Show one hand';
        $('handPill').textContent = 'NO HAND DETECTED';
        $('trackingState').textContent = 'SEARCHING';
        $('cursorPos').textContent = '—';
        $('confidence').textContent = '—';
        lastX = null;
        lastGesture = '';
        pinchLatched = false;
      }
    } catch (error) {
      console.error('Tracking frame error:', error);
    }
  }
  requestAnimationFrame(loop);
}

function drawLandmarks(points) {
  const w = canvas.width;
  const h = canvas.height;
  ctx.fillStyle = '#5eeaff';
  for (const point of points) {
    ctx.beginPath();
    ctx.arc((1 - point.x) * w, point.y * h, Math.max(3, w / 250), 0, Math.PI * 2);
    ctx.fill();
  }
}

function selectTile(x) {
  const tiles = [...document.querySelectorAll('.tile')];
  const width = document.querySelector('.camera-wrap').clientWidth;
  const index = Math.max(0, Math.min(tiles.length - 1, Math.floor((x / width) * tiles.length)));
  const selected = tiles[index];
  if (selected) {
    tiles.forEach(tile => tile.classList.toggle('selected', tile === selected));
    showMessage(selected.dataset.action + ' demo panel selected by pinch. Android app control requires a native app and explicit permissions.');
  }
}

function chooseTile(tile) {
  document.querySelectorAll('.tile').forEach(item => item.classList.toggle('selected', item === tile));
  showMessage(tile.dataset.action + ' demo panel selected. Android-wide app control is not available in a browser page.');
}

$('startBtn').addEventListener('click', () => {
  if (stream && !landmarker) {
    $('startBtn').disabled = true;
    $('startBtn').textContent = 'RETRYING TRACKER…';
    loadHandTracker().then(model => {
      landmarker = model;
      running = true;
      $('startBtn').disabled = false;
      $('startBtn').textContent = 'CAMERA ACTIVE';
      setStatus(true, 'HAND TRACKING ACTIVE');
      $('trackingState').textContent = 'SCANNING';
      requestAnimationFrame(loop);
    }).catch(error => {
      console.error(error);
      $('startBtn').disabled = false;
      $('startBtn').textContent = 'RETRY HAND TRACKING';
      showMessage('Hand tracker still could not load. Check internet access and try again.');
    });
  } else if (!stream) {
    start();
  }
});

document.querySelectorAll('.tile').forEach(tile => tile.addEventListener('click', () => chooseTile(tile)));
window.addEventListener('beforeunload', () => stream?.getTracks().forEach(track => track.stop()));
