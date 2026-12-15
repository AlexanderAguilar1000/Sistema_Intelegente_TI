import { Routes } from '@angular/router';
import { roleGuard } from './core/guards/role.guard';
import { IncidenteComponent } from './pages/Incidente/incidente.component';
import { IncidentDetailPageComponent } from './pages/Incidente/pages/incident-detail/incident-detail-page.component';
import { PanelComponent } from './pages/Panel/panel.component';
import { TecnicosComponent } from './pages/Tecnicos/tecnicos.component';

export const routes: Routes = [
    { path: 'panel', component: PanelComponent, canActivate: [roleGuard('Supervisor', '/mis-asignados')] },
    { path: 'incidentes', component: IncidenteComponent, canActivate: [roleGuard('Supervisor', '/mis-asignados')] },
    { path: 'incidentes/:id', component: IncidentDetailPageComponent },
    { path: 'mis-asignados', component: IncidenteComponent, canActivate: [roleGuard('Técnico', '/panel')], data: { view: 'technician' } },
    { path: 'administracion', component: TecnicosComponent },
    { path: '', pathMatch: 'full', redirectTo: 'panel' },
];
