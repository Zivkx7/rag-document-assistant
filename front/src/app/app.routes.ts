import { Routes } from '@angular/router';
import { Login } from './features/auth/login/login';
import { Register } from './features/auth/register/register';
import { Chat } from './features/chat/chat';
import { DocumentList } from './features/admin/documents/document-list/document-list';
import { UserList } from './features/admin/users/user-list/user-list';
import { Profile } from './features/profile/profile';
import { Shell } from './shared/layout/shell/shell';
import { authGuard } from './core/guards/auth.guard';
import { adminGuard } from './core/guards/admin.guard';

export const routes: Routes = [
  { path: 'login', component: Login },
  { path: 'register', component: Register },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: '', redirectTo: 'chat', pathMatch: 'full' },
      { path: 'chat', component: Chat },
      { path: 'profile', component: Profile },
      { path: 'admin/documents', component: DocumentList, canActivate: [adminGuard] },
      { path: 'admin/users', component: UserList, canActivate: [adminGuard] },
    ],
  },
  { path: '**', redirectTo: '' },
];
