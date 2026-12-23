package com.example.client;

import com.example.DancePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class Mod67Client implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(DancePayload.TYPE, (payload, context) -> {
			if (context.client().level == null) return;
			long now = context.client().level.getGameTime();
			for (int id : payload.ids()) {
				DanceClient.start(id, now, payload.duration());
			}
		});
	}
}
