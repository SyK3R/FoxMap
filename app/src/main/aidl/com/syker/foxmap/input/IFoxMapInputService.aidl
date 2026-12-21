package com.syker.foxmap.input;

interface IFoxMapInputService {
    oneway void touchDown(int id, int x, int y) = 1;
    oneway void touchMove(int id, int x, int y) = 2;
    oneway void touchUp(int id) = 3;
    void destroy() = 16777114;
}
