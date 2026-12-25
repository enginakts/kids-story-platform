import type { NavigatorScreenParams } from '@react-navigation/native';
import type { Account } from '../api/account';
import type { Child } from '../api/children';
import type { StoryRecipe } from '../api/stories';

export type AuthStackParamList = {
  Login: undefined;
  Register: undefined;
  ForgotPassword: undefined;
};

export type TabParamList = {
  Home: undefined;
  /** Reels: paylaşılan masallar. */
  Reels: undefined;
  Stories: undefined;
  Profile: undefined;
};

export type RootStackParamList = {
  Tabs: NavigatorScreenParams<TabParamList>;
  /**
   * childId verilirse sihirbazda o çocuk seçili gelir. recipe verilirse ("Aynı kahramanlarla yeni masal")
   * bütün seçimler doldurulur ve sihirbaz özet adımında açılır.
   */
  CreateStory: { childId?: number; recipe?: StoryRecipe } | undefined;
  /** Masal hazırlanırken bekleme ekranı. */
  StoryProgress: { storyId: number };
  /** Tam ekran masal okuyucu. */
  StoryReader: { storyId: number };
  /** Çocuk profilleri listesi (Profil ve ana sayfadan açılır). */
  Children: undefined;
  /** Bir çocuğun kayıtlı masalları (web'deki çocuk sayfası). */
  ChildStories: { child: Child };
  /** child verilirse düzenleme, verilmezse yeni profil. */
  ChildForm: { child: Child } | undefined;
  EditName: { account: Account };
  BillingContact: undefined;
  /** Kredi paketleri ve satın alma geçmişi. */
  /** notice: plan sınırından gelindiyse nedeni. */
  Credits: { notice: string } | undefined;
  /** hasPassword false: hesap Google ile açıldı, parola sorulmaz. */
  ChangePassword: { hasPassword: boolean };
  DeleteAccount: { hasPassword: boolean };
};
