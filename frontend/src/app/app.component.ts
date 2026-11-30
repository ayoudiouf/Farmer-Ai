import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { TrafficService } from './core/services/traffic.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet],
  template: `
    <router-outlet></router-outlet>
  `
})
export class AppComponent {
  constructor(private trafficService: TrafficService) {}
}
