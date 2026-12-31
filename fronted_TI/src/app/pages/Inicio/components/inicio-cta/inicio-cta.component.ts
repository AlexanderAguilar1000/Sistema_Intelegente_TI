import { Component, output } from '@angular/core';

@Component({
  selector: 'app-inicio-cta',
  standalone: true,
  templateUrl: './inicio-cta.component.html',
  styleUrl: './inicio-cta.component.css'
})
export class InicioCtaComponent {
  /** El usuario pide entrar al sistema. */
  enter = output<void>();
}
