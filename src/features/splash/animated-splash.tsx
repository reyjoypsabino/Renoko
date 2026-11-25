import { Image } from "expo-image";
import { useEffect } from "react";
import {
  ActivityIndicator,
  StyleSheet,
  useWindowDimensions,
  View,
} from "react-native";
import Animated, {
  Easing,
  ReduceMotion,
  useAnimatedStyle,
  useReducedMotion,
  useSharedValue,
  withDelay,
  withRepeat,
  withSequence,
  withSpring,
  withTiming,
  type SharedValue,
} from "react-native-reanimated";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { scheduleOnRN } from "react-native-worklets";
import Svg, {
  Defs,
  Ellipse,
  LinearGradient,
  Rect,
  Stop,
} from "react-native-svg";

import { AppText } from "@/components/app-text";
import { Banner } from "@/components/banner";
import { BrandHeart, GlowHeart } from "@/components/brand-heart";
import { Button } from "@/components/button";
import { EmergencyPill } from "@/components/emergency-pill";
import { Icon, type IconName } from "@/components/icon/icon";
import { useAppTheme } from "@/theme/theme-provider";

export type SplashState = "loading" | "slow" | "offline" | "error";

/** Figma frame width; positions below are in Figma points and scaled to the screen. */
const FRAME_W = 390;

const tiles: { icon: IconName; x: number; y: number }[] = [
  { icon: "pill", x: 14, y: 220 },
  { icon: "calendar", x: 6, y: 316 },
  { icon: "first-aid", x: 30, y: 411 },
  { icon: "clinic-plus", x: 324, y: 220 },
  { icon: "drop", x: 308, y: 411 },
];

const easeOut = Easing.out(Easing.cubic);
const easeInOut = Easing.inOut(Easing.sin);

/**
 * Figma iOS "splash / final | slow | offline | error" (64:2, 64:32, 64:70, 64:104).
 * Shown over the app while it starts. Emergency appears as soon as start-up is slow or fails.
 */
export function AnimatedSplash({
  state,
  visible,
  onHidden,
  onRetry,
  onLayout,
}: {
  state: SplashState;
  /** When false, the splash fades out and then calls onHidden. */
  visible: boolean;
  onHidden: () => void;
  onRetry: () => void;
  onLayout?: () => void;
}) {
  const { colors, spacing } = useAppTheme();
  const insets = useSafeAreaInsets();
  const { width } = useWindowDimensions();
  const reduceMotion = useReducedMotion();
  const s = Math.min(1, width / FRAME_W);

  // Entrance
  const glow = useSharedValue(0);
  const mascot = useSharedValue(0);
  const brand = useSharedValue(0);
  const tagline = useSharedValue(0);
  const tileIn = [
    useSharedValue(0),
    useSharedValue(0),
    useSharedValue(0),
    useSharedValue(0),
    useSharedValue(0),
  ];
  // Idle loops
  const bob = useSharedValue(0);
  const beat = useSharedValue(1);
  const drift = useSharedValue(0);
  // Exit
  const exit = useSharedValue(1);

  useEffect(() => {
    if (reduceMotion) {
      // Respect Reduce Motion: a short fade only, no movement and no loops.
      for (const v of [glow, mascot, brand, tagline, ...tileIn])
        v.value = withTiming(1, { duration: 250 });
      return;
    }
    glow.value = withTiming(1, { duration: 600, easing: easeOut });
    mascot.value = withDelay(
      150,
      withSpring(1, { damping: 11, stiffness: 90 }),
    );
    brand.value = withDelay(
      250,
      withTiming(1, { duration: 500, easing: easeOut }),
    );
    tagline.value = withDelay(
      450,
      withTiming(1, { duration: 500, easing: easeOut }),
    );
    tileIn.forEach((v, i) => {
      v.value = withDelay(
        550 + i * 90,
        withSpring(1, { damping: 9, stiffness: 140 }),
      );
    });
    bob.value = withDelay(
      900,
      withRepeat(
        withTiming(1, {
          duration: 1400,
          easing: easeInOut,
          reduceMotion: ReduceMotion.System,
        }),
        -1,
        true,
      ),
    );
    drift.value = withDelay(
      1100,
      withRepeat(
        withTiming(1, {
          duration: 2200,
          easing: easeInOut,
          reduceMotion: ReduceMotion.System,
        }),
        -1,
        true,
      ),
    );
    // Heartbeat: two quick beats, then a rest.
    beat.value = withDelay(
      700,
      withRepeat(
        withSequence(
          withTiming(1.14, { duration: 140 }),
          withTiming(1, { duration: 140 }),
          withTiming(1.1, { duration: 140 }),
          withTiming(1, { duration: 220 }),
          withTiming(1, { duration: 760 }),
        ),
        -1,
      ),
    );
    // Shared values are stable refs; run the entrance once.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [reduceMotion]);

  useEffect(() => {
    if (visible) return;
    exit.value = withTiming(
      0,
      { duration: reduceMotion ? 200 : 600, easing: easeOut },
      (done) => {
        // Runs on the UI thread; hop back to JS to unmount the splash.
        if (done) scheduleOnRN(onHidden);
      },
    );
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [visible]);

  const rootStyle = useAnimatedStyle(() => ({ opacity: exit.value }));
  const glowStyle = useAnimatedStyle(() => ({
    opacity: glow.value,
    transform: [{ scale: 0.7 + 0.3 * glow.value }],
  }));
  const mascotStyle = useAnimatedStyle(() => ({
    opacity: Math.min(1, mascot.value * 1.5),
    transform: [
      { translateY: (1 - mascot.value) * 60 * s - bob.value * 8 * s },
    ],
  }));
  const groundStyle = useAnimatedStyle(() => ({
    opacity: mascot.value * (1 - bob.value * 0.25),
    transform: [{ scaleX: 1 - bob.value * 0.1 }],
  }));
  const brandStyle = useAnimatedStyle(() => ({
    opacity: brand.value,
    transform: [{ translateY: (1 - brand.value) * -14 }],
  }));
  const heartStyle = useAnimatedStyle(() => ({
    transform: [{ scale: beat.value }],
  }));
  const taglineStyle = useAnimatedStyle(() => ({
    opacity: tagline.value,
    transform: [{ translateY: (1 - tagline.value) * 8 }],
  }));

  // Hero coordinates come from the Figma frame (x 0-390, y 200-548). They are drawn inside a
  // stage box that is centred in the space between the brand and the status area.
  const STAGE_Y = 200;
  const STAGE_H = 348;
  const at = (x: number, y: number, w: number, h: number) => ({
    position: "absolute" as const,
    left: x * s,
    top: (y - STAGE_Y) * s,
    width: w * s,
    height: h * s,
  });

  const showLoading = state === "slow";

  return (
    <Animated.View
      style={[StyleSheet.absoluteFill, rootStyle]}
      onLayout={onLayout}
      pointerEvents={visible ? "auto" : "none"}
      accessibilityViewIsModal
      accessibilityLabel="Renoko is starting"
    >
      {/* Figma background: background → background (28%) → primary-container */}
      <Svg style={StyleSheet.absoluteFill} width="100%" height="100%">
        <Defs>
          <LinearGradient id="bg" x1="0" y1="0" x2="0" y2="1">
            <Stop offset="0" stopColor={colors.background} />
            <Stop offset="0.28" stopColor={colors.background} />
            <Stop offset="1" stopColor={colors.primaryContainer} />
          </LinearGradient>
        </Defs>
        <Rect x="0" y="0" width="100%" height="100%" fill="url(#bg)" />
      </Svg>

      {/* Brand and hero form one group, centred on the screen, so the title stays close to the mascot. */}
      <View style={[styles.heroArea, { paddingTop: insets.top }]}>
        <View style={{ gap: spacing.sm, marginBottom: spacing.lg * s }}>
          <Animated.View
            style={[styles.brandRow, brandStyle]}
            accessibilityRole="header"
            accessibilityLabel="Renoko"
          >
            <Animated.View style={heartStyle}>
              <BrandHeart size={44 * s} />
            </Animated.View>
            <AppText
              weight="bold"
              color="onPrimaryContainer"
              style={{ fontSize: 40 * s, lineHeight: 48 * s }}
            >
              Renoko
            </AppText>
          </Animated.View>
          <Animated.View style={taglineStyle}>
            <AppText
              variant="secondary"
              weight="semibold"
              color="onPrimaryContainer"
              align="center"
            >
              Your daily partner for better health
            </AppText>
          </Animated.View>
        </View>

        <View style={{ width: FRAME_W * s, height: STAGE_H * s }}>
          <Animated.View style={[at(30, 204, 330, 299), glowStyle]}>
            <GlowHeart width={330 * s} />
          </Animated.View>
          <Animated.View style={[at(90, 518, 210, 30), groundStyle]}>
            <Svg width={210 * s} height={30 * s} viewBox="0 0 210 30">
              <Ellipse
                cx="105"
                cy="15"
                rx="105"
                ry="15"
                fill={colors.primary}
                fillOpacity={0.22}
              />
            </Svg>
          </Animated.View>
          <Animated.View style={[at(61, 200, 268, 314), mascotStyle]}>
            <Image
              source={require("@/assets/images/mascot/ai-companion.png")}
              style={StyleSheet.absoluteFill}
              contentFit="contain"
              contentPosition="center"
              accessible={false}
            />
          </Animated.View>

          {state !== "error" &&
            tiles.map((t, i) => (
              <FeatureTile
                key={t.icon}
                {...t}
                at={at}
                appear={tileIn[i]}
                drift={drift}
                index={i}
              />
            ))}
        </View>
      </View>

      {/* Status (Figma "status" group) */}
      <View
        style={[
          styles.status,
          {
            paddingBottom: insets.bottom + spacing.xl,
            gap: spacing.lg,
            paddingHorizontal: 17,
          },
        ]}
        accessibilityLiveRegion="polite"
      >
        {showLoading && (
          <View style={[styles.row, { gap: spacing.sm }]}>
            <ActivityIndicator color={colors.primary} />
            <AppText
              variant="secondary"
              weight="semibold"
              color="onPrimaryContainer"
            >
              Getting things ready…
            </AppText>
          </View>
        )}
        {state === "offline" && (
          <Banner
            kind="info"
            icon="wifi"
            text="You are offline. Your saved reminders and Emergency tools are ready."
          />
        )}
        {state === "error" && (
          <>
            <Banner
              kind="warning"
              text="Renoko could not start. Check your connection and try again."
            />
            <Button label="Try again" block onPress={onRetry} />
          </>
        )}
        {(showLoading || state === "error") && (
          <EmergencyPill style={styles.center} />
        )}
      </View>
    </Animated.View>
  );
}

function FeatureTile({
  icon,
  x,
  y,
  at,
  appear,
  drift,
  index,
}: {
  icon: IconName;
  x: number;
  y: number;
  at: (x: number, y: number, w: number, h: number) => object;
  appear: SharedValue<number>;
  drift: SharedValue<number>;
  index: number;
}) {
  const { colors, radius } = useAppTheme();
  // Alternate directions so the tiles float out of step.
  const dir = index % 2 === 0 ? 1 : -1;
  const style = useAnimatedStyle(() => ({
    opacity: appear.value,
    transform: [
      { scale: 0.5 + 0.5 * appear.value },
      { translateY: (drift.value - 0.5) * 8 * dir },
    ],
  }));
  return (
    <Animated.View
      style={[
        at(x, y, 52, 52),
        styles.tile,
        {
          backgroundColor: colors.surface,
          borderColor: colors.divider,
          borderRadius: radius.lg,
        },
        style,
      ]}
      accessible={false}
    >
      <Icon name={icon} size={26} color="primary" />
    </Animated.View>
  );
}

const styles = StyleSheet.create({
  brandRow: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: 10,
  },
  tile: { borderWidth: 1, alignItems: "center", justifyContent: "center" },
  heroArea: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    paddingBottom: 24,
  },
  // Overlaid at the bottom so the hero stays centred whether or not a message shows.
  status: {
    position: "absolute",
    left: 0,
    right: 0,
    bottom: 0,
    alignItems: "stretch",
  },
  row: { flexDirection: "row", alignItems: "center", justifyContent: "center" },
  center: { alignSelf: "center" },
});
