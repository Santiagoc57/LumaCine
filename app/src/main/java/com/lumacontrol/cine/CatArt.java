package com.lumacontrol.cine;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.util.ArrayList;
import static java.lang.Math.*;

/** Original pixel art and choreography from WindowCat, drawn at 24 fps with Android Canvas. */
final class CatArt {
    static final int FRAMES = 480, CYCLE_MS = 20000;
    private static final int INK = 0xff1a0c08, WHITE = 0xfffef7ee, SHADE = 0xfff3e2d1;
    private static final int ORANGE = 0xfff99a36, COCOA = 0xffb98659;
    private final Paint paint = new Paint();
    private Canvas canvas;

    private static int color(char key) {
        return switch (key) {
            case '#' -> INK;
            case 'w' -> WHITE;
            case 's' -> SHADE;
            case 'o' -> ORANGE;
            case 'b' -> COCOA;
            case 'B' -> 0xffa2754e;
            case 't' -> 0xffc66f25;
            case 'e' -> 0xffffb39b;
            case 'p' -> 0xfff89484;
            case 'P' -> 0xffd65c64;
            case 'r' -> 0xffea5263;
            case 'R' -> 0xffa52d50;
            case 'x' -> 0xffffffff;
            default -> 0;
        };
    }

    // Cache horizontal runs once. Drawing a frame allocates no bitmaps or collections.
    private static final class Run {
        final int x, width, color;
        Run(int x, int width, int color) { this.x = x; this.width = width; this.color = color; }
    }

    private static final class Sprite {
        final Run[][] rows;
        Sprite(String... lines) {
            rows = new Run[lines.length][];
            for (int y = 0; y < lines.length; y++) {
                String s = lines[y];
                ArrayList<Run> row = new ArrayList<>();
                for (int x = 0; x < s.length();) {
                    int begin = x;
                    char key = s.charAt(x++);
                    while (x < s.length() && s.charAt(x) == key) x++;
                    int color = color(key);
                    if (color != 0) row.add(new Run(begin, x - begin, color));
                }
                rows[y] = row.toArray(new Run[0]);
            }
        }
    }

    private static final Sprite facing = new Sprite(
            ".###.............###.",
            ".#bB#...........#te#.",
            ".#eeb#.........#tee#.",
            ".#eepb#.......#teee#.",
            ".#eeepb#######oeeee#.",
            ".#eeeebbbBwBbooeeee#.",
            ".#eeebBbbbwbbboopee#.",
            ".#eebbbbbwwwbootope#.",
            ".#bbbbbbwwwwwoooooo#.",
            "#bbbbbbwwwwwwooooooo#",
            "#bbbbwwwwwwwwwoooooo#",
            "#bbbwwwwwwwwwwwooooo#",
            "#bwwwwwwwwwwwwwooooo#",
            "#wwwwwwwowwwwwwooooo#",
            "#wwwwwwowppwwwwwoooo#",
            "#wwwwwwwwwpwwwwwwwww#",
            ".#wwwwww#w#w#wwwwww#.",
            "..#wwwwww#w#wwwwww#..",
            "...##wwwwwwwwwww##...",
            ".....#sssssssss#.....");

    private static final Sprite sitting = new Sprite(
            "....##wwssssssssww##...",
            "....#wwwwwwwwwwwwww#...",
            "...##wwwwwwwwwwwwww##..",
            "...#wwwwwwwwwwwwwwww#..",
            "..#wwwwwwwwwwwwwwwww#..",
            "..#wwwwwwwwwwwwwwwwww#.",
            ".#wwwwwwwwwwwwwwwwwww#.",
            ".#wwww#wwwwwwwwww#www#.",
            "##wwww#wwwwswwwww#www##",
            "#wwwww#wwww#wwwww#wwww#",
            "#wwwww#wwww#wwwww#wwww#",
            "#wwwww#wwww#wwwws#wwww#",
            "#wwwwww#www#wwww#wwwww#",
            "#wwwwww#www#wwww#wwwww#",
            ".#wwwww#www#wwww#wwwws#",
            ".#wwww##www#wwww##www#.",
            "..#sss#wwww#wwwww#ss#..",
            "...####wwsw#wwssw###...",
            "......#####.#####......");

    private static final Sprite seatedTail = new Sprite(
            ".......####.",
            "......#bbbb#",
            "....##bbbbb#",
            "...#bbbbbbb#",
            "...#bbbbb##.",
            "...#ooob##..",
            "...#ooob#...",
            "...#oooo#...",
            "...#oooo#...",
            "....#oooo#..",
            "....#oooo#..",
            ".....#ooo#..",
            ".....#oww#..",
            ".....#www#..",
            ".....#www#..",
            "....##ww#...",
            "...#wwww#...",
            "..#wwwww#...",
            ".#wwwww#....",
            "#wwwww#.....",
            "#ssss#......",
            "#####.......");

    private static final Sprite head = new Sprite(
            "..##..........###.",
            "..#b#........#te#.",
            "..#eb#......#tee#.",
            "..#eep#....#teee#.",
            "..#eeeb####beeee#.",
            ".#eeebBbBbtooeee#.",
            ".#eebbbBbbwootee#.",
            ".#bbbbbbbwwooooo#.",
            ".#bbbbwwwwwwooooo#",
            "#bbbbwwwwwwwooooo#",
            "#bbbwwwwwwwwwoooo#",
            "#wwwwwwwwowwwoooo#",
            "#wwwwwwwowepwwooo#",
            "#wwwwwwwwwewwwwws#",
            ".#wwwwww#w#w#wwws#",
            "..#wwwwww#w#wwww#.",
            "...#wwwwwwwwwww#..",
            "....#swwwwwwww#...",
            "......sss#####....");

    private static final Sprite eyes = new Sprite(
            "x#",
            "##",
            "##");

    private static final Sprite happy = new Sprite(
            ".##.",
            "#..#");

    private static final Sprite heart = new Sprite(
            ".rr.rr.",
            "rprrrrr",
            "rrrrrrr",
            ".rrrrr.",
            "..rrr..",
            "...r...");

    private static final Sprite yarn = new Sprite(
            "..RRR..",
            ".Rpppr.",
            "RprrprR",
            "RrrprrR",
            "RrprprR",
            ".RrrrR.",
            "..RRR..");

    private static final Sprite paw = new Sprite(
            ".###.",
            "#www#",
            "#wsw#",
            ".###.");

    private static final Sprite body = new Sprite(
            ".......########..............",
            "......#ooooobbb#####.........",
            "....##booooobbbbbbbb###......",
            "..##bbbooobbbbbbbbbwwww#.....",
            ".#bbbbwooobbbwbbbbwwwwww###..",
            "#wwbbwwwoooowwwbbwwwwwwwwss##",
            "#wwwwwwwwoowwwwwwwwwwwwwwwws#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwwww#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwwww#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwwws#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwwws#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwww#.",
            "#wwwwwwwwwwwwwwwwwwwwwwwws##.",
            "#wwwwwwswwwwwwwwwwwwwws###...",
            ".#wwwww#########wwwwww#......",
            "..#####.........######.......");

    private static final Sprite chest = new Sprite(
            ".###########.",
            "#swwwwwwwwss#",
            "#swwwwwwwwss#",
            "#swwwwwwwwss#",
            "#swwwwwwwwss#",
            "#swwwwwwwwss#",
            "#sswwwwwwwss#",
            ".#sswwwwsss#.",
            "..#########..");

    private static final Sprite tail = new Sprite(
            "..###.......",
            ".#bbb#......",
            "#bbbb#......",
            "#bbbb#......",
            "#bbbb#......",
            "#bbb#.......",
            "#ooo#.......",
            "#ooo#.......",
            "#ooo##......",
            ".#ooo#......",
            ".#oooo#.....",
            ".#oooo##....",
            "..#ooooo####",
            "...#oooooobb",
            "....##ooooww",
            "......######");

    private static final Sprite pads = new Sprite(
            ".###.",
            "#pwp#",
            "#wPw#",
            "#wpw#",
            ".###.");

    private static final Sprite belly = new Sprite(
            ".......###############......",
            "....###swwwwwwwwwwwwws##....",
            "...#sswwwwwwwwwwwwwwwwws#...",
            "..#sswwwwwwwwwwwwwwwwwwws#..",
            ".#wwwwwwwwwwwwwwwwwwwwwwws#.",
            "#wwwwwwwwwwwwwwwwwwwwwwwwws#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwws#",
            "#wwwwwwwwwwwwppwwwwwwwwwwws#",
            "#wwwwwwwwwwwwwwwwwwwwwwwwss#",
            ".#wwwwwwwwwwwwwwwwwwwwwwss#.",
            "..#wwwwwwwwwwwwwwwwwwwsss#..",
            "...##wwwwwwwwwwwwssssss##...",
            ".....##################.....");

    private static final Sprite hind = new Sprite(
            "...#wwwwwwwws",
            "..#wwwwwwwws#",
            "..#wwwwwww##.",
            ".#wwwwwww#...",
            ".#wwwwww#....",
            "#wwwww##.....",
            "#wwww#.......",
            "#www#........",
            "#www#........",
            "#www#........",
            "#wwww#.......",
            "#wwwww#......",
            ".#wsww#......",
            "..####.......");

    private static final Sprite front = new Sprite(
            "swwwww#.",
            "swwwww#.",
            "#wwwww#.",
            "#wwww#..",
            "#wwww#..",
            "#wwww#..",
            "#wwww#..",
            "#wwww#..",
            "#wwww#..",
            "#wwww#..",
            "#wwwww#.",
            "#wwwwww#",
            ".#wwsww#",
            "..#####.");

    private static final Sprite farHind = new Sprite(
            "..#sssss#.",
            "..#sssss#.",
            "..#sssss#.",
            "..#ssss#..",
            ".#ssss#...",
            "#ssss#....",
            "#ssss#....",
            "#ssss#....",
            "#ssss#....",
            "#ssss#....",
            "#sssss#...",
            ".#swsww#..",
            "..#####...");

    private static final Sprite farFront = new Sprite(
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#ssss#..",
            "#sssss#.",
            ".#swsw#.",
            "..####..");

    private void block(int x, int y, int w, int h, int color) {
        paint.setColor(color);
        canvas.drawRect(x, y, x + w, y + h, paint);
    }

    private void row(Run[] runs, int x, int y) {
        for (Run run : runs) block(x + run.x, y, run.width, 1, run.color);
    }

    private void sprite(Sprite sprite, int x, int y) {
        for (int i = 0; i < sprite.rows.length; i++) row(sprite.rows[i], x, y + i);
    }

    static int actionFrame(int frame) {
        if (frame < 56) return frame - 48;
        if (frame < 80) return 8;
        if (frame < 280) return frame - 72;
        if (frame < 304) return 208;
        return frame - 96;
    }

    private static float clamp(float f) { return max(0, min(f, 1)); }
    private static float progress(int f, int a, int b) { return clamp((float) (f - a) / (b - a)); }
    private static float smooth(float x) { return x * x * (3 - 2 * x); }
    static float ease(int f, int a, int b) { return smooth(progress(f, a, b)); }
    private static float arc(float x) { return 4 * x * (1 - x); }
    private static float wave(int f, int period) { return (float) sin(2 * PI * f / period); }
    private static boolean between(int f, int a, int b) { return f >= a && f <= b; }

    static float position(int f) {
        if (f < 54) return .30f * progress(f, 2, 42);
        if (f < 89) return .30f + .43f * progress(f, 54, 78);
        if (f < 212) return .73f + .27f * progress(f, 89, 121);
        if (f < 339) return 1 - .44f * progress(f, 212, 252);
        return .56f * (1 - progress(f, 339, 380));
    }

    void draw(Canvas c, int f, boolean pet, boolean quiet, int advance, float right) {
        canvas = c;
        boolean blink = pet || between(f, -19, -17) || between(f, 32, 34) || between(f, 147, 150)
                || between(f, 236, 238) || between(f, 358, 360);
        boolean jumping = between(f, 54, 78);
        int height = jumping ? round(24 * arc(progress(f, 54, 78))) : 0;
        if (jumping) {
            int radius = 13 - height / 4;
            block(-radius, -1, 2 * radius, 2, 0x47522e29);
        }
        int ball;
        if (f < 130) ball = 24;
        else if (f < 210) ball = 24 - round(11 * ease(f, 130, 151) + 36 * ease(f, 153, 186));
        else if (f < 254) ball = -23;
        else if (f < 335) ball = -23 + round(20 * (ease(f, 254, 275) - ease(f, 315, 335)));
        else ball = -23 + round(46 * ease(f, 366, 383));
        boolean juggling = between(f, 254, 335);
        if (!juggling) {
            int lift = round(8 * arc(progress(f, 100, 119)) + 14 * arc(progress(f, 153, 178))
                    + 27 * arc(progress(f, 366, 383)));
            sprite(yarn, min(ball, (int) right - 5) - 3, -7 - lift);
        }
        c.save();
        if (between(f, 212, 376)) c.scale(-1, 1);
        if (between(f, 42, 53)) crouch(progress(f, 42, 51), blink);
        else if (jumping) flip(progress(f, 54, 78), height, blink);
        else if (between(f, 79, 88)) crouch(1 - progress(f, 81, 88), blink);
        else if (between(f, 121, 131)) crouch(progress(f, 121, 131), blink);
        else if (between(f, 132, 205)) hang(f, blink);
        else if (between(f, 206, 211) || f >= 380 || f <= 1) sit(blink);
        else if (between(f, 8, 9)) {
            walk(0, 0, 0, 0, false);
            face(5, -34, blink, false);
        } else if (between(f, 2, 7)) turn(progress(f, 2, 7), blink);
        else if (between(f, 212, 217)) turn(progress(f, 212, 217), blink);
        else if (between(f, 374, 379)) turn(1 - progress(f, 374, 379), blink);
        else if (between(f, 252, 263)) crouch(progress(f, 252, 263), blink);
        else if (between(f, 264, 327)) onBack(f, blink);
        else if (between(f, 328, 338)) crouch(1 - progress(f, 328, 338), blink);
        else {
            int stride = f < 212 ? advance - 5 : -advance;
            int bob = between(floorMod(stride, 6), 2, 3) ? 1 : 0;
            walk(stride, bob, wave(f, 45), 0, true);
            face(5, -34 - bob, blink, false);
        }
        c.restore();
        if (juggling) {
            float lifted = ease(f, 254, 275) - ease(f, 315, 335);
            float toss = between(f, 275, 314) ? arc(((f - 275) % 20) / 20f) : 0;
            float lob = f < 275 ? arc(progress(f, 254, 275)) : arc(progress(f, 315, 335));
            sprite(yarn, ball - 3, -7 - round(19 * lifted + 12 * toss + 15 * lob));
        }
        if (pet) {
            int y = between(f, 132, 205) ? -19 : between(f, 264, 327) ? -32 : -37 - height / 2;
            sprite(heart, f < 212 ? -20 : 13, y - (quiet ? 0 : round(2 * wave(f, 24))));
        }
        canvas = null;
    }

    private void face(int x, int y, boolean shut, boolean straight) {
        int left = x - (straight ? 2 : 1), top = y - 3;
        sprite(straight ? facing : head, left, top);
        int level = top + (straight ? 11 : 9) + (shut ? 1 : 0);
        for (int i = 0; i < 2; i++) {
            int eyeX = left + (straight ? 5 + i * 9 : 6 + i * 7);
            sprite(shut ? happy : eyes, eyeX - (shut ? 1 : 0), level);
            if (!straight && !shut) {
                block(eyeX, level, 1, 1, INK);
                paint.setColor(0xffffffff);
                canvas.drawRect(eyeX + .2f, level + .1f, eyeX + 1.1f, level + 1.05f, paint);
            }
        }
    }

    private void seated() {
        sprite(seatedTail, 8, -23);
        sprite(sitting, -11, -19);
    }

    private void sit(boolean blink) {
        seated();
        face(-8, -36, blink, true);
    }

    private void turn(float t, boolean blink) {
        float p = smooth(t);
        if (p < .5f) seated();
        else walk(0, 0, 0, 0, false);
        face(-8 + round(13 * p), -36 + round(2 * p + 2 * arc(p)), blink, p < .5f);
    }

    private void crouch(float amount, boolean blink) {
        int down = round(6 * smooth(amount));
        walk(0, 0, 0, down, false);
        face(5, -34 + 2 * down, blink, false);
    }

    private void flip(float t, int height, boolean blink) {
        float fold = smooth(clamp(t * 5)) - smooth(clamp((t - .8f) * 5));
        int tuck = round(5 * fold);
        canvas.save();
        canvas.translate(0, -10 - height);
        canvas.rotate(360 * smooth(clamp((t - .06f) / .88f)));
        canvas.save();
        canvas.translate(-10, 0);
        canvas.rotate(-112 * fold);
        sprite(tail, -13, -15);
        canvas.restore();
        canvas.save();
        canvas.rotate(-32 * fold);
        sprite(body, -14, -8);
        canvas.restore();
        sprite(paw, -15 + tuck, 6 + tuck / 2);
        sprite(paw, -9 + tuck, 5 + tuck / 2);
        sprite(paw, 8 - tuck, 6);
        sprite(paw, 13 - tuck, 4);
        canvas.translate(12 - tuck, -5 + tuck);
        canvas.rotate(40 * fold);
        face(-8, -8, blink || (t >= .34f && t <= .72f), false);
        canvas.restore();
    }

    private void hang(int f, boolean blink) {
        float down = ease(f, 132, 143) - ease(f, 193, 205);
        int y = -24 + round(24 * down);
        float swing = wave(f - 138, 32) * down;
        int hip = round(5 * swing), kick = round(2 * wave(f, 14) * down);
        canvas.save();
        canvas.translate(hip - 5, y + 17);
        canvas.rotate(18 * swing);
        sprite(tail, -12, -10 + kick);
        canvas.restore();
        sprite(chest, hip - 6, y + 12);
        sprite(pads, hip - 6, y + 19 + kick);
        sprite(pads, hip + 2, y + 19 - kick);
        int reach = round(7 * arc(progress(f, 147, 159)));
        int shoulder = y + 15;
        for (int h = min(0, shoulder); h <= max(0, shoulder); h++) {
            float part = shoulder == 0 ? 0 : (float) h / shoulder;
            int shift = round(part * hip), bend = round(4 * part * part);
            block(-10 + shift + bend, h, 4, 1, INK);
            block(-9 + shift + bend, h, 2, 1, WHITE);
            block(7 + shift - bend, h, 4, 1, INK);
            block(8 + shift - bend, h, 2, 1, WHITE);
        }
        face(-8 + hip / 3 + round(7 * (1 - ease(f, 132, 141))), y, blink, f >= 136);
        int grip = round(3 * (1 - down));
        sprite(paw, -11 + grip, -2);
        if (reach > 0) {
            block(7, -reach, 4, reach + 1, INK);
            block(8, -reach, 2, reach + 1, WHITE);
        }
        sprite(reach > 0 ? pads : paw, 7 - grip, -2 - reach);
    }

    private void onBack(int f, boolean blink) {
        float roll = ease(f, 264, 273) - ease(f, 318, 327);
        float wriggle = wave(f, 20);
        int lift = round(6 * roll), tip = round(3 * wriggle);
        for (int i = 0; i <= 15; i++) {
            int y = -5 - round((.5f + .5f * wave(f, 26)) * i * i / 28);
            block(-12 - i, y, 2, 5, INK);
            block(-12 - i, y + 1, 2, 3, between(i, 6, 8) || i > 12 ? COCOA : ORANGE);
        }
        int catchHeight = round(4 * (1 - arc((max(0, min(f - 275, 40)) % 20) / 20f)) * roll);
        legUp(-8, -10 - lift - tip, -2, SHADE);
        legUp(4, -11 - lift - catchHeight, -2, SHADE);
        sprite(belly, -15, -13);
        legUp(-10, -11 - lift + tip, -4, WHITE);
        legUp(5, -10 - lift - catchHeight, -5, WHITE);
        canvas.save();
        canvas.translate(15, -13);
        canvas.rotate(132 * roll + 4 * wriggle);
        face(-8, -8, blink || between(f, 277, 288) || between(f, 304, 314), true);
        canvas.restore();
    }

    private void legUp(int base, int top, int offset, int color) {
        for (int y = top + 2; y <= -8; y++) {
            float part = (float) (-7 - y) / (-7 - top);
            int x = base + round(offset * part * part);
            block(x, y, 5, 1, INK);
            block(x + 1, y, 3, 1, color);
        }
        sprite(pads, base + offset, top);
    }

    private static final int[] REACH = {3, 2, 1, 0, -1, -2, -3, -3, -2, 0, 2, 3};
    private static final int[] LIFT = {0, 0, 0, 0, 0, 0, 0, 1, 2, 2, 2, 1};

    private void walk(int stride, int bob, float swing, int down, boolean moving) {
        int top = -14 + down - bob;
        int a = moving ? floorMod(stride + 4, REACH.length) : 3;
        int b = moving ? floorMod(stride + 10, REACH.length) : 3;
        limb(farHind, -11, a, top);
        limb(farFront, 6, b, top);
        sprite(tail, -23, -33 - bob + down + round(swing));
        sprite(body, -15, -25 - bob + down);
        limb(hind, -18, b, top);
        limb(front, 1, a, top);
    }

    private void limb(Sprite part, int x, int step, int top) {
        int dx = REACH[step], dy = LIFT[step], heel = -4 - dy;
        int bend = (part == hind || part == farHind) ? -1 : 1;
        for (int y = top; y < -dy; y++) {
            float t = progress(y, top, heel);
            int line = y >= heel ? 10 + y - heel : round(10 * t);
            int shift = round(smooth(t) * dx + bend * arc(t) * dy * .32f);
            if (line < part.rows.length) row(part.rows[line], x + shift, y);
        }
    }
}
