Hit discHit = getDiscHit(strikerX, strikerY, dx, dy, strikerRadius);
Hit wallHit = getWallHit(strikerX, strikerY, dx, dy, strikerRadius);

if (discHit != null && discHit.t < wallHit.t) {
    // الشعاع متجه نحو هذا القرص تحديداً ضمن نطاق تصادمه
    canvas.drawLine(strikerX, strikerY, discHit.x, discHit.y, linePaint);
    canvas.drawCircle(discHit.x, discHit.y, strikerRadius * 0.85f, ringPaint);

    float cDx = discHit.hitDisc.x - discHit.x;
    float cDy = discHit.hitDisc.y - discHit.y;
    float cLen = (float) Math.hypot(cDx, cDy);
    if (cLen > 0.01f) {
        drawWallBounces(canvas, discHit.hitDisc.x, discHit.hitDisc.y, cDx / cLen, cDy / cLen, discHit.hitDisc.r);
    }
} else {
    // خارج نطاق أي قرص: ارسم مسار المضرب والارتداد على الحائط فقط
    drawWallBounces(canvas, strikerX, strikerY, dx, dy, strikerRadius);
}
