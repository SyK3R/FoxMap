package com.syker.foxmap.input;

interface IFoxMapInputService {
    oneway void touchDown(int id, int x, int y) = 1;
    oneway void touchMove(int id, int x, int y) = 2;
    oneway void touchUp(int id) = 3;
    oneway void aimStart(String helper, int x, int y, int percent, int m1x, int m1y, int m2x, int m2y) = 4;
    oneway void aimStop() = 5;
    void destroy() = 16777114;
}
