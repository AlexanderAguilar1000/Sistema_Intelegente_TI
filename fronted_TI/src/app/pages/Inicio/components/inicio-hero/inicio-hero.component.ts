import { Component, output } from '@angular/core';

@Component({
  selector: 'app-inicio-hero',
  standalone: true,
  templateUrl: './inicio-hero.component.html',
  styleUrl: './inicio-hero.component.css'
})
export class InicioHeroComponent {
  /** El usuario pide entrar al sistema. */
  enter = output<void>();
}
