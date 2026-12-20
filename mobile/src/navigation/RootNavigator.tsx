import { ActivityIndicator, StyleSheet, View } from 'react-native';
import {
  DefaultTheme,
  NavigationContainer,
  type Theme,
} from '@react-navigation/native';
import {
  createBottomTabNavigator,
  type BottomTabBarProps,
} from '@react-navigation/bottom-tabs';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import BottomNav from '../components/BottomNav';
import { useAuth } from '../auth/AuthContext';
import ForgotPasswordScreen from '../screens/auth/ForgotPasswordScreen';
import LoginScreen from '../screens/auth/LoginScreen';
import RegisterScreen from '../screens/auth/RegisterScreen';
import ChildFormScreen from '../screens/children/ChildFormScreen';
import ChildrenScreen from '../screens/children/ChildrenScreen';
import ChildStoriesScreen from '../screens/children/ChildStoriesScreen';
import CreateStoryScreen from '../screens/create/CreateStoryScreen';
import StoryProgressScreen from '../screens/create/StoryProgressScreen';
import HomeScreen from '../screens/home/HomeScreen';
import BillingContactScreen from '../screens/profile/BillingContactScreen';
import ChangePasswordScreen from '../screens/profile/ChangePasswordScreen';
import CreditsScreen from '../screens/profile/CreditsScreen';
import DeleteAccountScreen from '../screens/profile/DeleteAccountScreen';
import EditNameScreen from '../screens/profile/EditNameScreen';
import ProfileScreen from '../screens/profile/ProfileScreen';
import ReelsScreen from '../screens/reels/ReelsScreen';
import StoriesScreen from '../screens/stories/StoriesScreen';
import StoryReaderScreen from '../screens/stories/StoryReaderScreen';
import { colors } from '../theme';
import type {
  AuthStackParamList,
  RootStackParamList,
  TabParamList,
} from './types';

const AuthStack = createNativeStackNavigator<AuthStackParamList>();
const RootStack = createNativeStackNavigator<RootStackParamList>();
const Tabs = createBottomTabNavigator<TabParamList>();

const theme: Theme = {
  ...DefaultTheme,
  colors: {
    ...DefaultTheme.colors,
    background: colors.background,
    card: colors.surface,
    text: colors.ink,
    border: colors.hairline,
    primary: colors.accent,
  },
};

const renderTabBar = (props: BottomTabBarProps) => <BottomNav {...props} />;

function MainTabs() {
  return (
    <Tabs.Navigator
      tabBar={renderTabBar}
      screenOptions={{ headerShown: false }}
    >
      <Tabs.Screen
        name="Home"
        component={HomeScreen}
        options={{ title: 'Ana sayfa' }}
      />
      <Tabs.Screen
        name="Reels"
        component={ReelsScreen}
        options={{ title: 'Keşfet' }}
      />
      <Tabs.Screen
        name="Stories"
        component={StoriesScreen}
        options={{ title: 'Masallarım' }}
      />
      <Tabs.Screen
        name="Profile"
        component={ProfileScreen}
        options={{ title: 'Profil' }}
      />
    </Tabs.Navigator>
  );
}

export default function RootNavigator() {
  const { status } = useAuth();

  if (status === 'loading') {
    return (
      <View style={styles.loading}>
        <ActivityIndicator
          size="large"
          color={colors.accent}
          accessibilityLabel="Yükleniyor"
        />
      </View>
    );
  }

  return (
    <NavigationContainer
      theme={theme}
      documentTitle={{ formatter: () => 'Masal Dünyası' }}
    >
      {status === 'signedIn' ? (
        <RootStack.Navigator screenOptions={{ headerShown: false }}>
          <RootStack.Screen name="Tabs" component={MainTabs} />
          <RootStack.Screen
            name="Children"
            component={ChildrenScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="ChildStories"
            component={ChildStoriesScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="ChildForm"
            component={ChildFormScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="EditName"
            component={EditNameScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="BillingContact"
            component={BillingContactScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="Credits"
            component={CreditsScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="ChangePassword"
            component={ChangePasswordScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="DeleteAccount"
            component={DeleteAccountScreen}
            options={{ animation: 'slide_from_right' }}
          />
          <RootStack.Screen
            name="CreateStory"
            component={CreateStoryScreen}
            options={{
              presentation: 'fullScreenModal',
              animation: 'slide_from_bottom',
            }}
          />
          <RootStack.Screen
            name="StoryProgress"
            component={StoryProgressScreen}
            options={{ presentation: 'fullScreenModal', animation: 'fade' }}
          />
          <RootStack.Screen
            name="StoryReader"
            component={StoryReaderScreen}
            options={{ presentation: 'fullScreenModal', animation: 'fade' }}
          />
        </RootStack.Navigator>
      ) : (
        <AuthStack.Navigator
          screenOptions={{ headerShown: false, animation: 'slide_from_right' }}
        >
          <AuthStack.Screen name="Login" component={LoginScreen} />
          <AuthStack.Screen name="Register" component={RegisterScreen} />
          <AuthStack.Screen
            name="ForgotPassword"
            component={ForgotPasswordScreen}
          />
        </AuthStack.Navigator>
      )}
    </NavigationContainer>
  );
}

const styles = StyleSheet.create({
  loading: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.background,
  },
});
