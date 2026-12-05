package com.hitnumbers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Hit Numbers - client-side mod.
 * Har safar boshqa mavjudot (zombie, o'yinchi, bot...) zarba yeb HP yo'qotsa,
 * uning tepasida uchib chiqadigan zarar raqamini ko'rsatadi.
 * Yoqish/o'chirish: tugma (standart K) - Controls > Key Binds > Hit Numbers.
 */
public class HitNumbersClient implements ClientModInitializer {
	public static final String MOD_ID = "hitnumbers";

	// ================= SOZLAMALAR (xohlasang o'zgartir) =================
	/** Raqam necha tick yashaydi (20 tick = 1 soniya). */
	private static final int LIFETIME_TICKS = 30;
	/** Raqam yuqoriga necha blok ko'tariladi. */
	private static final double RISE_BLOCKS = 0.8;
	/** Umumiy o'lcham (1.0 = oddiy). */
	private static final float BASE_SCALE = 1.0f;
	/** Davolanishni (yashil +raqam) ham ko'rsatish. */
	private static final boolean SHOW_HEALING = false;
	/** Shundan kichik HP o'zgarishi e'tiborga olinmaydi. */
	private static final float MIN_CHANGE = 0.05f;
	/** Bundan uzoqdagi raqamlar chizilmaydi (blok). */
	private static final double MAX_DISTANCE = 48.0;
	/** Zarar shu qiymatdan katta bo'lsa - qizil (kuchli zarba). */
	private static final float BIG_HIT = 6.0f;
	/** Zarar shu qiymatdan katta bo'lsa - oltin rang, katta (mace smash kabi). */
	private static final float HUGE_HIT = 15.0f;
	// =====================================================================

	private static boolean enabled = true;
	private static KeyMapping toggleKey;

	private static final Map<Integer, Float> LAST_HEALTH = new HashMap<>();
	private static final List<Popup> POPUPS = new ArrayList<>();
	private static final Random RANDOM = new Random();

	private static final class Popup {
		final double x;
		final double y;
		final double z;
		final float amount;
		final boolean heal;
		int age = 0;

		Popup(double x, double y, double z, float amount, boolean heal) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.amount = amount;
			this.heal = heal;
		}
	}

	@Override
	public void onInitializeClient() {
		loadConfig();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		toggleKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key." + MOD_ID + ".toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

		ClientTickEvents.END_CLIENT_TICK.register(HitNumbersClient::onTick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(MOD_ID, "numbers"),
				HitNumbersClient::render);
	}

	// ---------------------------------------------------------------- tick

	private static void onTick(Minecraft mc) {
		while (toggleKey.consumeClick()) {
			enabled = !enabled;
			saveConfig();
			if (!enabled) {
				POPUPS.clear();
				LAST_HEALTH.clear();
			}
			if (mc.player != null) {
				mc.player.displayClientMessage(
						Component.literal("Hit Numbers: " + (enabled ? "YOQILDI" : "O'CHIRILDI")), true);
			}
		}

		if (mc.level == null || mc.player == null) {
			POPUPS.clear();
			LAST_HEALTH.clear();
			return;
		}
		if (!enabled) {
			return;
		}

		// Raqamlar yoshini oshirish / eskilarini o'chirish
		Iterator<Popup> it = POPUPS.iterator();
		while (it.hasNext()) {
			Popup p = it.next();
			p.age++;
			if (p.age > LIFETIME_TICKS) {
				it.remove();
			}
		}

		// Har bir jonzotning HP sini oldingi tick bilan solishtirish
		Set<Integer> seen = new HashSet<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || entity == mc.player) {
				continue;
			}
			int id = living.getId();
			seen.add(id);

			float now = living.getHealth() + living.getAbsorptionAmount();
			Float before = LAST_HEALTH.put(id, now);
			if (before == null) {
				continue; // yangi paydo bo'ldi - raqam ko'rsatmaymiz
			}

			float diff = before - now;
			if (diff >= MIN_CHANGE) {
				spawn(living, diff, false);
			} else if (SHOW_HEALING && -diff >= 0.5f) {
				spawn(living, -diff, true);
			}
		}
		LAST_HEALTH.keySet().retainAll(seen);
	}

	private static void spawn(LivingEntity entity, float amount, boolean heal) {
		if (POPUPS.size() > 200) {
			return;
		}
		double x = entity.getX() + (RANDOM.nextDouble() - 0.5) * 0.6;
		double y = entity.getY() + entity.getBbHeight() * 0.85 + RANDOM.nextDouble() * 0.2;
		double z = entity.getZ() + (RANDOM.nextDouble() - 0.5) * 0.6;
		POPUPS.add(new Popup(x, y, z, amount, heal));
	}

	// -------------------------------------------------------------- render

	private static void render(GuiGraphics graphics, DeltaTracker tracker) {
		if (!enabled || POPUPS.isEmpty()) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			return;
		}

		float pt = tracker.getGameTimeDeltaPartialTick(false);
		Camera camera = mc.gameRenderer.getMainCamera();
		Vec3 camPos = camera.position();

		// --- kamera oldinga qaragan vektor (f) ---
		double fx;
		double fy;
		double fz;
		if (mc.options.getCameraType().isFirstPerson()) {
			double yaw = Math.toRadians(mc.player.getViewYRot(pt));
			double pitch = Math.toRadians(mc.player.getViewXRot(pt));
			double cp = Math.cos(pitch);
			fx = -Math.sin(yaw) * cp;
			fy = -Math.sin(pitch);
			fz = Math.cos(yaw) * cp;
		} else {
			// 3-shaxs ko'rinishida kamera o'yinchi boshiga qarab turadi
			double ex = lerp(pt, mc.player.xo, mc.player.getX());
			double ey = lerp(pt, mc.player.yo, mc.player.getY()) + mc.player.getEyeHeight();
			double ez = lerp(pt, mc.player.zo, mc.player.getZ());
			fx = ex - camPos.x;
			fy = ey - camPos.y;
			fz = ez - camPos.z;
			double len = Math.sqrt(fx * fx + fy * fy + fz * fz);
			if (len < 1.0e-4) {
				return;
			}
			fx /= len;
			fy /= len;
			fz /= len;
		}

		// o'ng vektor (r) = f x (0,1,0), yuqori vektor (u) = r x f
		double rx = -fz;
		double rz = fx;
		double rl = Math.sqrt(rx * rx + rz * rz);
		if (rl < 1.0e-6) {
			rx = 1.0;
			rz = 0.0;
		} else {
			rx /= rl;
			rz /= rl;
		}
		double ux = -rz * fy;
		double uy = rz * fx - rx * fz;
		double uz = rx * fy;

		double tanHalfFov = Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
		double aspect = (double) mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
		int screenW = graphics.guiWidth();
		int screenH = graphics.guiHeight();

		for (Popup p : POPUPS) {
			float t = Math.min(1.0f, (p.age + pt) / (float) LIFETIME_TICKS);
			double rise = RISE_BLOCKS * (1.0 - (1.0 - t) * (1.0 - t)); // avval tez, keyin sekin

			double dx = p.x - camPos.x;
			double dy = p.y + rise - camPos.y;
			double dz = p.z - camPos.z;

			double depth = dx * fx + dy * fy + dz * fz;
			if (depth < 0.3 || depth > MAX_DISTANCE) {
				continue; // orqada yoki juda uzoqda
			}
			double xc = dx * rx + dz * rz;
			double yc = dx * ux + dy * uy + dz * uz;

			double ndcX = (xc / depth) / (tanHalfFov * aspect);
			double ndcY = (yc / depth) / tanHalfFov;
			if (ndcX < -1.2 || ndcX > 1.2 || ndcY < -1.2 || ndcY > 1.2) {
				continue; // ekrandan tashqarida
			}
			float sx = (float) ((ndcX + 1.0) * 0.5 * screenW);
			float sy = (float) ((1.0 - ndcY) * 0.5 * screenH);

			// rang va o'lcham zarar kuchiga qarab
			int rgb;
			float sizeMul;
			if (p.heal) {
				rgb = 0x55FF55;
				sizeMul = 1.0f;
			} else if (p.amount >= HUGE_HIT) {
				rgb = 0xFFAA00;
				sizeMul = 1.6f;
			} else if (p.amount >= BIG_HIT) {
				rgb = 0xFF5555;
				sizeMul = 1.25f;
			} else {
				rgb = 0xFFFFFF;
				sizeMul = 1.0f;
			}

			// uzoqroqda kichikroq
			float distScale = (float) Math.max(0.6, Math.min(1.6, 6.0 / depth));
			float scale = BASE_SCALE * sizeMul * distScale;

			// oxirgi 40% umrida asta so'nadi
			float fade = t < 0.6f ? 1.0f : (1.0f - t) / 0.4f;
			int alpha = (int) (255.0f * fade);
			if (alpha < 8) {
				continue;
			}
			int color = (alpha << 24) | rgb;

			String text = (p.heal ? "+" : "") + String.format(Locale.ROOT, "%.1f", p.amount);
			int w = mc.font.width(text);

			graphics.pose().pushMatrix();
			graphics.pose().translate(sx, sy);
			graphics.pose().scale(scale, scale);
			graphics.drawString(mc.font, text, -w / 2, -mc.font.lineHeight / 2, color, true);
			graphics.pose().popMatrix();
		}
	}

	private static double lerp(double t, double a, double b) {
		return a + (b - a) * t;
	}

	// -------------------------------------------------------------- config

	private static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".properties");
	}

	private static void loadConfig() {
		Path path = configPath();
		if (!Files.exists(path)) {
			return;
		}
		try (var in = Files.newBufferedReader(path)) {
			Properties props = new Properties();
			props.load(in);
			enabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));
		} catch (IOException ignored) {
			// o'qib bo'lmasa standart holat (yoqilgan) qoladi
		}
	}

	private static void saveConfig() {
		try (var out = Files.newBufferedWriter(configPath())) {
			Properties props = new Properties();
			props.setProperty("enabled", Boolean.toString(enabled));
			props.store(out, "Hit Numbers");
		} catch (IOException ignored) {
			// saqlab bo'lmasa - jiddiy emas
		}
	}
}
