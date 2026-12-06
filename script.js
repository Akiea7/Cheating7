const canvas = document.getElementById('rulerCanvas');
const ctx = canvas.getContext('2d');

const bgInput = document.getElementById('bgInput');
const toggleBouncesBtn = document.getElementById('toggleBouncesBtn');
const lockBoardBtn = document.getElementById('lockBoardBtn');
const resetBtn = document.getElementById('resetBtn');
const angleDisplay = document.getElementById('angleDisplay');

let bgImage = null;
let isBoardLocked = false;
let maxBounces = 2;
let activeDragTarget = null;

let board = {
    x: 40,
    y: 120,
    width: 300,
    height: 300
};

// المضرب (الأخضر)
let striker = { x: 160, y: 380, radius: 16 };
// نقطة توجيه رمية المضرب (مقبض صغير للتحكم باتجاه المضرب بدقة)
let aimDirHandle = { x: 185, y: 270, radius: 12 };
// القرص الهدف المراد إدخاله (الوردي)
let targetCoin = { x: 190, y: 250, radius: 13 };

function resizeCanvas() {
    const rect = canvas.parentElement.getBoundingClientRect();
    canvas.width = rect.width;
    canvas.height = rect.height;
    draw();
}

function resetPositions() {
    const margin = 35;
    const size = Math.min(canvas.width - margin * 2, canvas.height - 160);
    board.x = (canvas.width - size) / 2;
    board.y = (canvas.height - size) / 2;
    board.width = size;
    board.height = size;

    striker.x = board.x + board.width * 0.42;
    striker.y = board.y + board.height * 0.82;

    targetCoin.x = board.x + board.width * 0.52;
    targetCoin.y = board.y + board.height * 0.45;

    aimDirHandle.x = targetCoin.x - 10;
    aimDirHandle.y = targetCoin.y + 15;
    draw();
}

bgInput.addEventListener('change', (e) => {
    const file = e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = (event) => {
        const img = new Image();
        img.onload = () => {
            bgImage = img;
            draw();
        };
        img.src = event.target.result;
    };
    reader.readAsDataURL(file);
});

toggleBouncesBtn.addEventListener('click', () => {
    maxBounces = (maxBounces % 4) + 1;
    toggleBouncesBtn.textContent = `الارتدادات: ${maxBounces}`;
    draw();
});

lockBoardBtn.addEventListener('click', () => {
    isBoardLocked = !isBoardLocked;
    lockBoardBtn.textContent = isBoardLocked ? '🔒 الإطار مقفل' : '🔓 قفل الإطار';
    lockBoardBtn.classList.toggle('active', isBoardLocked);
    draw();
});

resetBtn.addEventListener('click', resetPositions);

// تقاطع الشعاع مع الجدران
function getWallIntersection(ox, oy, dx, dy, bounds, r = 0) {
    let tMin = Infinity;
    let normal = { x: 0, y: 0 };

    if (dx < 0) {
        const t = (bounds.x + r - ox) / dx;
        if (t > 0.001 && t < tMin) { tMin = t; normal = { x: 1, y: 0 }; }
    }
    if (dx > 0) {
        const t = (bounds.x + bounds.width - r - ox) / dx;
        if (t > 0.001 && t < tMin) { tMin = t; normal = { x: -1, y: 0 }; }
    }
    if (dy < 0) {
        const t = (bounds.y + r - oy) / dy;
        if (t > 0.001 && t < tMin) { tMin = t; normal = { x: 0, y: 1 }; }
    }
    if (dy > 0) {
        const t = (bounds.y + bounds.height - r - oy) / dy;
        if (t > 0.001 && t < tMin) { tMin = t; normal = { x: 0, y: -1 }; }
    }

    return {
        x: ox + dx * tMin,
        y: oy + dy * tMin,
        t: tMin,
        normal
    };
}

// تقاطع شعاع المضرب مع دائرة القرص الهدف (Ghost Ball)
function getCircleHit(ox, oy, dx, dy, cx, cy, combinedRadius) {
    const fx = ox - cx;
    const fy = oy - cy;
    const b = 2 * (fx * dx + fy * dy);
    const c = (fx * fx + fy * fy) - combinedRadius * combinedRadius;
    const discriminant = b * b - 4 * c;

    if (discriminant < 0) return null;

    const t = (-b - Math.sqrt(discriminant)) / 2;
    if (t <= 0.001) return null;

    return {
        x: ox + dx * t,
        y: oy + dy * t,
        t: t
    };
}

function drawRayPath(startX, startY, dirX, dirY, bounces, color, radiusOffset = 0) {
    let currX = startX;
    let currY = startY;
    let currDx = dirX;
    let currDy = dirY;

    for (let i = 0; i <= bounces; i++) {
        const hit = getWallIntersection(currX, currY, currDx, currDy, board, radiusOffset);

        ctx.beginPath();
        ctx.moveTo(currX, currY);
        ctx.lineTo(hit.x, hit.y);
        ctx.strokeStyle = i === 0 ? color : `rgba(0, 229, 255, ${1 - i * 0.22})`;
        ctx.lineWidth = i === 0 ? 3 : 2;
        ctx.setLineDash(i === 0 ? [] : [6, 6]);
        ctx.stroke();
        ctx.setLineDash([]);

        ctx.beginPath();
        ctx.arc(hit.x, hit.y, 4, 0, Math.PI * 2);
        ctx.fillStyle = '#00e5ff';
        ctx.fill();

        const dot = currDx * hit.normal.x + currDy * hit.normal.y;
        currDx = currDx - 2 * dot * hit.normal.x;
        currDy = currDy - 2 * dot * hit.normal.y;
        currX = hit.x;
        currY = hit.y;
    }
}

function draw() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    if (bgImage) {
        const scale = Math.min(canvas.width / bgImage.width, canvas.height / bgImage.height);
        const w = bgImage.width * scale;
        const h = bgImage.height * scale;
        ctx.drawImage(bgImage, (canvas.width - w) / 2, (canvas.height - h) / 2, w, h);
    }

    // الإطار
    ctx.strokeStyle = isBoardLocked ? 'rgba(0, 230, 118, 0.6)' : 'rgba(255, 193, 7, 0.9)';
    ctx.lineWidth = 2;
    ctx.strokeRect(board.x, board.y, board.width, board.height);

    if (!isBoardLocked) {
        const corners = [
            { x: board.x, y: board.y },
            { x: board.x + board.width, y: board.y + board.height }
        ];
        ctx.fillStyle = '#ffc107';
        corners.forEach(c => {
            ctx.beginPath();
            ctx.arc(c.x, c.y, 10, 0, Math.PI * 2);
            ctx.fill();
        });
    }

    // الجيوب الأربعة
    const pockets = [
        { x: board.x, y: board.y },
        { x: board.x + board.width, y: board.y },
        { x: board.x, y: board.y + board.height },
        { x: board.x + board.width, y: board.y + board.height }
    ];
    ctx.fillStyle = 'rgba(255, 82, 82, 0.35)';
    pockets.forEach(p => {
        ctx.beginPath();
        ctx.arc(p.x, p.y, 16, 0, Math.PI * 2);
        ctx.fill();
    });

    // حساب اتجاه رمية المضرب من الدائرة الخضراء إلى مقبض التوجيه
    let dx = aimDirHandle.x - striker.x;
    let dy = aimDirHandle.y - striker.y;
    const len = Math.hypot(dx, dy);

    if (len > 1) {
        dx /= len;
        dy /= len;

        const deg = Math.round(Math.atan2(-dy, dx) * (180 / Math.PI));
        angleDisplay.textContent = `الزاوية: ${deg}°`;

        // فحص هل المضرب راح يصطدم بالقرص الهدف؟
        const combinedR = striker.radius + targetCoin.radius;
        const coinHit = getCircleHit(striker.x, striker.y, dx, dy, targetCoin.x, targetCoin.y, combinedR);
        const wallHit = getWallIntersection(striker.x, striker.y, dx, dy, board, striker.radius);

        if (coinHit && coinHit.t < wallHit.t) {
            // 1. رسم خط المضرب لحد لحظة الاصطدام
            ctx.beginPath();
            ctx.moveTo(striker.x, striker.y);
            ctx.lineTo(coinHit.x, coinHit.y);
            ctx.strokeStyle = '#00e676';
            ctx.lineWidth = 2.5;
            ctx.stroke();

            // 2. رسم دائرة شبحية (Ghost Ball) توضح مكان المضرب لحظة الضربة
            ctx.beginPath();
            ctx.arc(coinHit.x, coinHit.y, striker.radius, 0, Math.PI * 2);
            ctx.strokeStyle = 'rgba(0, 230, 118, 0.6)';
            ctx.setLineDash([4, 4]);
            ctx.stroke();
            ctx.setLineDash([]);

            // 3. حساب اتجاه انطلاق القرص الهدف (من نقطة التلامس إلى مركز القرص)
            let coinDx = targetCoin.x - coinHit.x;
            let coinDy = targetCoin.y - coinHit.y;
            const cLen = Math.hypot(coinDx, coinDy);
            coinDx /= cLen;
            coinDy /= cLen;

            // رسم مسار القرص الهدف وارتداداته بالأصفر الساطع
            drawRayPath(targetCoin.x, targetCoin.y, coinDx, coinDy, maxBounces, '#ffea00', targetCoin.radius);

            // 4. رسم مسار انحراف المضرب بعد الضربة بخط أبيض خفيف
            const dot = dx * coinDx + dy * coinDy;
            let defDx = dx - dot * coinDx;
            let defDy = dy - dot * coinDy;
            const dLen = Math.hypot(defDx, defDy);
            if (dLen > 0.05) {
                defDx /= dLen;
                defDy /= dLen;
                const defWall = getWallIntersection(coinHit.x, coinHit.y, defDx, defDy, board, striker.radius);
                ctx.beginPath();
                ctx.moveTo(coinHit.x, coinHit.y);
                ctx.lineTo(defWall.x, defWall.y);
                ctx.strokeStyle = 'rgba(255, 255, 255, 0.35)';
                ctx.lineWidth = 1.5;
                ctx.setLineDash([4, 4]);
                ctx.stroke();
                ctx.setLineDash([]);
            }
        } else {
            // إذا ماكو اصطدام بالقرص، يرسم ارتداد المضرب العادي
            drawRayPath(striker.x, striker.y, dx, dy, maxBounces, '#00e676', striker.radius);
        }
    }

    // رسم المضرب (الأخضر)
    ctx.beginPath();
    ctx.arc(striker.x, striker.y, striker.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(0, 230, 118, 0.3)';
    ctx.fill();
    ctx.lineWidth = 2.5;
    ctx.strokeStyle = '#00e676';
    ctx.stroke();

    // رسم مقبض التوجيه الصغير (الأبيض) على خط التصويب
    ctx.beginPath();
    ctx.arc(aimDirHandle.x, aimDirHandle.y, aimDirHandle.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 255, 255, 0.25)';
    ctx.fill();
    ctx.lineWidth = 2;
    ctx.strokeStyle = '#ffffff';
    ctx.stroke();

    // رسم القرص الهدف (الوردي)
    ctx.beginPath();
    ctx.arc(targetCoin.x, targetCoin.y, targetCoin.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 64, 129, 0.35)';
    ctx.fill();
    ctx.lineWidth = 2.5;
    ctx.strokeStyle = '#ff4081';
    ctx.stroke();
}

function getPointerPos(e) {
    const rect = canvas.getBoundingClientRect();
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const clientY = e.touches ? e.touches[0].clientY : e.clientY;
    return { x: clientX - rect.left, y: clientY - rect.top };
}

function handleStart(e) {
    const pos = getPointerPos(e);

    if (Math.hypot(pos.x - aimDirHandle.x, pos.y - aimDirHandle.y) <= 26) {
        activeDragTarget = 'aimDir';
    } else if (Math.hypot(pos.x - targetCoin.x, pos.y - targetCoin.y) <= 28) {
        activeDragTarget = 'targetCoin';
    } else if (Math.hypot(pos.x - striker.x, pos.y - striker.y) <= 30) {
        activeDragTarget = 'striker';
    } else if (!isBoardLocked) {
        if (Math.hypot(pos.x - board.x, pos.y - board.y) <= 25) {
            activeDragTarget = 'topLeft';
        } else if (Math.hypot(pos.x - (board.x + board.width), pos.y - (board.y + board.height)) <= 25) {
            activeDragTarget = 'bottomRight';
        }
    }
}

function handleMove(e) {
    if (!activeDragTarget) return;
    e.preventDefault();
    const pos = getPointerPos(e);

    if (activeDragTarget === 'aimDir') {
        aimDirHandle.x = pos.x;
        aimDirHandle.y = pos.y;
    } else if (activeDragTarget === 'targetCoin') {
        targetCoin.x = Math.max(board.x + 15, Math.min(board.x + board.width - 15, pos.x));
        targetCoin.y = Math.max(board.y + 15, Math.min(board.y + board.height - 15, pos.y));
    } else if (activeDragTarget === 'striker') {
        const dx = pos.x - striker.x;
        const dy = pos.y - striker.y;
        striker.x = Math.max(board.x + 15, Math.min(board.x + board.width - 15, pos.x));
        striker.y = Math.max(board.y + 15, Math.min(board.y + board.height - 15, pos.y));
        // تحريك مقبض التوجيه مع المضرب للحفاظ على الزاوية أو تسهيل الضبط
        aimDirHandle.x += dx;
        aimDirHandle.y += dy;
    } else if (activeDragTarget === 'topLeft') {
        const right = board.x + board.width;
        const bottom = board.y + board.height;
        board.x = Math.min(pos.x, right - 100);
        board.y = Math.min(pos.y, bottom - 100);
        board.width = right - board.x;
        board.height = bottom - board.y;
    } else if (activeDragTarget === 'bottomRight') {
        board.width = Math.max(100, pos.x - board.x);
        board.height = Math.max(100, pos.y - board.y);
    }
    draw();
}

function handleEnd() {
    activeDragTarget = null;
}

canvas.addEventListener('mousedown', handleStart);
canvas.addEventListener('mousemove', handleMove);
window.addEventListener('mouseup', handleEnd);

canvas.addEventListener('touchstart', handleStart, { passive: false });
canvas.addEventListener('touchmove', handleMove, { passive: false });
window.addEventListener('touchend', handleEnd);

window.addEventListener('resize', resizeCanvas);
resizeCanvas();
resetPositions();
