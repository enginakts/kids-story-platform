import { useEffect, useRef, type ReactNode } from 'react';
import { Animated, Easing, Platform } from 'react-native';
import { motion, spacing } from '../../theme';

type Props = { animate: boolean; children: ReactNode };

/** Sihirbaz adımının kısa giriş hareketi; `animate` yalnızca ilk çizimde okunur. */
export default function StepIn({ animate, children }: Props) {
  const progress = useRef(new Animated.Value(animate ? 0 : 1)).current;
  const enters = useRef(animate).current;
  useEffect(() => {
    if (!enters) return;
    const entering = Animated.timing(progress, {
      toValue: 1,
      duration: motion.enter,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: Platform.OS !== 'web',
    });
    entering.start();
    return () => entering.stop();
  }, [enters, progress]);
  const translateY = progress.interpolate({
    inputRange: [0, 1],
    outputRange: [spacing.xs, 0],
  });
  return (
    <Animated.View style={{ opacity: progress, transform: [{ translateY }] }}>
      {children}
    </Animated.View>
  );
}
