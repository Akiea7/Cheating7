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

// حدود الرقعة المربعة (قابلة للتعديل باللمس)
let board = {
    x: 40,
    y: 120,
    width: 300,
    height: 300
};

// نقطة الانطلاق (Striker) ونقطة الهدف (Aim Handle)
let striker = { x: 190, y: 380, radius: 14 };
let aimHandle = { x: 190, y: 240, radius: 16 };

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

    striker.x = board.x + board.width / 2;
    striker.y = board.y + board.height * 0.82;

    aimHandle.x = board.x + board.width / 2;
    aimHandle.y = board.y + board.height * 0.45;
    draw();
}

// تحميل صورة خلفية للمعايرة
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

// حساب تقاطع الشعاع مع جدران الإطار الأربعة
function getRayIntersection(ox, oy, dx, dy, bounds) {
    let tMin = Infinity;
    let normal = { x: 0, y: 0 };

    // الجدار الأيسر
    if (dx < 0) {
        const t = (bounds.x - ox) / dx;
        if (t > 0.001 && t < tMin) {
            tMin = t;
            normal = { x: 1, y: 0 };
        }
    }
    // الجدار الأيمن
    if (dx > 0) {
        const t = (bounds.x + bounds.width - ox) / dx;
        if (t > 0.001 && t < tMin) {
            tMin = t;
            normal = { x: -1, y: 0 };
        }
    }
    // الجدار العلوي
    if (dy < 0) {
        const t = (bounds.y - oy) / dy;
        if (t > 0.001 && t < tMin) {
            tMin = t;
            normal = { x: 0, y: 1 };
        }
    }
    // الجدار السفلي
    if (dy > 0) {
        const t = (bounds.y + bounds.height - oy) / dy;
        if (t > 0.001 && t < tMin) {
            tMin = t;
            normal = { x: 0, y: -1 };
        }
    }

    return {
        x: ox + dx * tMin,
        y: oy + dy * tMin,
        normal
    };
}

function draw() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);

    // رسم صورة الخلفية إن وجدت
    if (bgImage) {
        const scale = Math.min(canvas.width / bgImage.width, canvas.height / bgImage.height);
        const w = bgImage.width * scale;
        const h = bgImage.height * scale;
        const x = (canvas.width - w) / 2;
        const y = (canvas.height - h) / 2;
        ctx.drawImage(bgImage, x, y, w, h);
    }

    // رسم حدود الإطار
    ctx.strokeStyle = isBoardLocked ? 'rgba(0, 230, 118, 0.6)' : 'rgba(255, 193, 7, 0.9)';
    ctx.lineWidth = 2;
    ctx.strokeRect(board.x, board.y, board.width, board.height);

    // رسم مقابض الزوايا إذا لم يكن الإطار مقفلاً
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

    // رسم الجيوب الأربعة كمرجع بصري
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

    // حساب متجه التصويب
    let dx = aimHandle.x - striker.x;
    let dy = aimHandle.y - striker.y;
    const len = Math.hypot(dx, dy);

    if (len > 1) {
        dx /= len;
        dy /= len;

        // تحديث قراءة الزاوية
        const deg = Math.round(Math.atan2(-dy, dx) * (180 / Math.PI));
        angleDisplay.textContent = `الزاوية: ${deg}°`;

        // رسم مسار الأشعة والارتدادات
        let currX = striker.x;
        let currY = striker.y;
        let currDx = dx;
        let currDy = dy;

        for (let i = 0; i <= maxBounces; i++) {
            const hit = getRayIntersection(currX, currY, currDx, currDy, board);

            ctx.beginPath();
            ctx.moveTo(currX, currY);
            ctx.lineTo(hit.x, hit.y);
            ctx.strokeStyle = i === 0 ? '#00e676' : `rgba(0, 229, 255, ${1 - i * 0.2})`;
            ctx.lineWidth = i === 0 ? 2.5 : 2;
            ctx.setLineDash(i === 0 ? [] : [6, 6]);
            ctx.stroke();
            ctx.setLineDash([]);

            // نقطة الارتداد
            ctx.beginPath();
            ctx.arc(hit.x, hit.y, 4, 0, Math.PI * 2);
            ctx.fillStyle = '#00e5ff';
            ctx.fill();

            // حساب الانعكاس: R = D - 2(D·N)N
            const dot = currDx * hit.normal.x + currDy * hit.normal.y;
            currDx = currDx - 2 * dot * hit.normal.x;
            currDy = currDy - 2 * dot * hit.normal.y;
            currX = hit.x;
            currY = hit.y;
        }
    }

    // رسم نقطة الانطلاق (Striker)
    ctx.beginPath();
    ctx.arc(striker.x, striker.y, striker.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(0, 230, 118, 0.3)';
    ctx.fill();
    ctx.lineWidth = 2.5;
    ctx.strokeStyle = '#00e676';
    ctx.stroke();

    // رسم مقبض توجيه الهدف (Aim Handle)
    ctx.beginPath();
    ctx.arc(aimHandle.x, aimHandle.y, aimHandle.radius, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255, 64, 129, 0.25)';
    ctx.fill();
    ctx.lineWidth = 2;
    ctx.strokeStyle = '#ff4081';
    ctx.stroke();
}

// التعامل مع أحداث اللمس والماوس
function getPointerPos(e) {
    const rect = canvas.getBoundingClientRect();
    const clientX = e.touches ? e.touches[0].clientX : e.clientX;
    const clientY = e.touches ? e.touches[0].clientY : e.clientY;
    return {
        x: clientX - rect.left,
        y: clientY - rect.top
    };
}

function handleStart(e) {
    const pos = getPointerPos(e);

    if (Math.hypot(pos.x - aimHandle.x, pos.y - aimHandle.y) <= 30) {
        activeDragTarget = 'aim';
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

    if (activeDragTarget === 'aim') {
        aimHandle.x = pos.x;
        aimHandle.y = pos.y;
    } else if (activeDragTarget === 'striker') {
        striker.x = Math.max(board.x + 15, Math.min(board.x + board.width - 15, pos.x));
        striker.y = Math.max(board.y + 15, Math.min(board.y + board.height - 15, pos.y));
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
