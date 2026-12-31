import { Component, output } from '@angular/core';

@Component({
  selector: 'app-inicio-footer',
  standalone: true,
  templateUrl: './inicio-footer.component.html',
  styleUrl: './inicio-footer.component.css'
})
export class InicioFooterComponent {
  /** El usuario pide entrar al sistema. */
  enter = output<void>();
}
