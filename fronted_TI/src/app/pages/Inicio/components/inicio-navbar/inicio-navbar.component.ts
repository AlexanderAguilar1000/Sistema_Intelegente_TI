import { Component, output } from '@angular/core';

@Component({
  selector: 'app-inicio-navbar',
  standalone: true,
  templateUrl: './inicio-navbar.component.html',
  styleUrl: './inicio-navbar.component.css'
})
export class InicioNavbarComponent {
  /** El usuario pide entrar al sistema. */
  enter = output<void>();
}
