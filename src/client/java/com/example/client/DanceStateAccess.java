package com.example.client;

/** Данные танца, добавляемые в состояние отрисовки моба (реализует миксин). */
public interface DanceStateAccess {
	float mod67$getTime();
	float mod67$getK();
	float mod67$getPivot();
	boolean mod67$isSkip();
	void mod67$set(float time, float k, float pivot, boolean skip);
}
