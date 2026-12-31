import { Component, ViewEncapsulation, signal } from '@angular/core';
import { UsuarioComponent } from '../Usuarios/usuario.component';
import { InicioNavbarComponent } from './components/inicio-navbar/inicio-navbar.component';
import { InicioHeroComponent } from './components/inicio-hero/inicio-hero.component';
import { InicioFeaturesComponent } from './components/inicio-features/inicio-features.component';
import { InicioHowComponent } from './components/inicio-how/inicio-how.component';
import { InicioTechComponent } from './components/inicio-tech/inicio-tech.component';
import { InicioCtaComponent } from './components/inicio-cta/inicio-cta.component';
import { InicioFooterComponent } from './components/inicio-footer/inicio-footer.component';

/** Página de inicio pública (RF-17): no muestra el menú ni la barra del sistema. */
@Component({
  selector: 'app-inicio',
  standalone: true,
  imports: [
    InicioNavbarComponent,
    InicioHeroComponent,
    InicioFeaturesComponent,
    InicioHowComponent,
    InicioTechComponent,
    InicioCtaComponent,
    InicioFooterComponent,
    UsuarioComponent,
  ],
  templateUrl: './inicio.component.html',
  styleUrl: './inicio.component.css',
  encapsulation: ViewEncapsulation.None
})
export class InicioComponent {
  selectorOpen = signal(false);
}
