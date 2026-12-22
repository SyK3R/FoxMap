package com.syker.foxmap.input;

interface IFoxMapInputService {
    oneway void touchDown(int id, int x, int y) = 1;
    oneway void touchMove(int id, int x, int y) = 2;
    oneway void touchUp(int id) = 3;
    oneway void aimStart(String helper, int x, int y, int percent, int tapX, int tapY) = 4;
    oneway void aimStop() = 5;
    String status() = 6;
    int[] cursor(int screenWidth, int screenHeight) = 7;
    void destroy() = 16777114;
}
