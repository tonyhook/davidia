import { Injectable } from '@angular/core';

@Injectable({ providedIn: 'root' })
export class SessionToken {
  get value() {
    return sessionStorage.getItem('authorization');
  }

  save(token: string) {
    sessionStorage.setItem('authorization', token);
  }

  clear() {
    sessionStorage.removeItem('authorization');
  }
}
