/**
 * Yalnızca masaüstündeki telefon önizlemesi için web girişi (react-native-web).
 * Telefonda çalışan giriş noktası kökteki index.js'tir.
 */
import { AppRegistry } from 'react-native';
import App from '../App';
import { name as appName } from '../app.json';

AppRegistry.registerComponent(appName, () => App);
AppRegistry.runApplication(appName, { rootTag: document.getElementById('root') });
