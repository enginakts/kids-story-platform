import type { NavigatorScreenParams } from '@react-navigation/native';
import type { Account } from '../api/account';
import type { Child } from '../api/children';

export type AuthStackParamList = {
  Login: undefined;
  Register: undefined;
  ForgotPassword: undefined;
};

export type TabParamList = {
  Home: undefined;
  Stories: undefined;
  Children: undefined;
  Profile: undefined;
};

export type RootStackParamList = {
  Tabs: NavigatorScreenParams<TabParamList>;
  /** childId verilirse sihirbazda o çocuk seçili gelir. */
  CreateStory: { childId: number } | undefined;
  /** Masal hazırlanırken bekleme ekranı. */
  StoryProgress: { storyId: number };
  /** Tam ekran masal okuyucu. */
  StoryReader: { storyId: number };
  /** child verilirse düzenleme, verilmezse yeni profil. */
  ChildForm: { child: Child } | undefined;
  EditName: { account: Account };
  BillingContact: undefined;
  /** Kredi paketleri ve satın alma geçmişi. */
  Credits: undefined;
  ChangePassword: undefined;
  DeleteAccount: undefined;
};
