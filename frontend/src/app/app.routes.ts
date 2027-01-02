import { Routes } from '@angular/router';
import { Home } from './pages/home';
import { Login } from './pages/login';
import { authGuard } from './session/auth.guard';

export const routes: Routes = [
  { path: '', component: Home, canActivate: [authGuard] },
  { path: 'login', component: Login },
  { path: '**', redirectTo: '' },
];
