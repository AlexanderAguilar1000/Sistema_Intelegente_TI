import { Component, computed, inject, signal } from '@angular/core';
import { Router, RouterOutlet } from '@angular/router';
import { SidebarComponent, SidebarUser } from '../sidebar/sidebar.component';
import { TopbarComponent } from '../topbar/topbar.component';
import { UsuarioComponent } from '../../pages/Usuarios/usuario.component';
import { AuthService } from '../../pages/Usuarios/services/auth.service';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, SidebarComponent, TopbarComponent, UsuarioComponent],
  templateUrl: './shell.component.html',
  styleUrl: './shell.component.css'
})
/** Marco de las pantallas del sistema: menú lateral, barra superior y selector de usuario. */
export class ShellComponent {
  private auth = inject(AuthService);
  private router = inject(Router);

  // Sin usuario activo se abre el selector (simula el inicio de sesión)
  selectorOpen = signal(this.auth.activeUser() === null);

  currentUser = computed<SidebarUser>(
    () => this.auth.activeUser() ?? { fullName: 'Sin usuario', role: 'Supervisor' }
  );

  /** Vuelve a la página de inicio (RF-17). El usuario se borra ya fuera de la vista, para que no reaccione. */
  logout(): void {
    this.router
      .navigateByUrl('/')
      .then((left) => {
        if (left) this.auth.logout();
      })
      .catch(() => {});
  }
}
