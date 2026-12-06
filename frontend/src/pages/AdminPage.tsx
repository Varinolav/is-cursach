import { useState } from 'react';
import { get } from '../api';
import { useLoad } from '../components/common';
import CrudTable, { Field } from '../components/CrudTable';

/** Справочники администратора (FR-03): продукты, нефтебазы, АЗС, резервуары, бензовозы, отсеки и ограничения. */
export default function AdminPage() {
  const [tab, setTab] = useState('products');
  const [version, setVersion] = useState(0);
  const refresh = () => setVersion(version + 1);
  const { data: products } = useLoad(() => get('/products'), [version]);
  const { data: depots } = useLoad(() => get('/depots'), [version]);
  const { data: stations } = useLoad(() => get('/stations'), [version]);
  const { data: trucks } = useLoad(() => get('/trucks'), [version]);
  const { data: compartments } = useLoad(() => get('/compartments'), [version]);
  const { data: axles } = useLoad(() => get('/axle-groups'), [version]);

  const opt = (rows: any[] | null, label: (r: any) => string) => (rows ?? []).map(r => ({ value: r.id, label: label(r) }));
  const truckName = (id: number) => trucks?.find((t: any) => t.id === id)?.reg_number ?? id;
  const productOpt = opt(products, p => p.name);
  const depotOpt = opt(depots, d => d.name);
  const stationOpt = opt(stations, s => s.name);
  const truckOpt = opt(trucks, t => t.reg_number);
  const compOpt = opt(compartments, c => `${truckName(c.truck_id)} / отсек ${c.number}`);
  const axleOpt = opt(axles, a => `${truckName(a.truck_id)} / ${a.name}`);

  const tabs: Record<string, { title: string; endpoint: string; fields: Field[]; keys?: [string, string] }> = {
    products: {
      title: 'Продукты', endpoint: '/products', fields: [
        { name: 'name', label: 'Название', type: 'text' },
        { name: 'density', label: 'Плотность, кг/л', type: 'number' },
      ],
    },
    depots: {
      title: 'Нефтебазы', endpoint: '/depots', fields: [
        { name: 'name', label: 'Название', type: 'text' },
        { name: 'address', label: 'Адрес', type: 'text' },
        { name: 'latitude', label: 'Широта', type: 'number' },
        { name: 'longitude', label: 'Долгота', type: 'number' },
      ],
    },
    stock: {
      title: 'Запасы продуктов на нефтебазах', endpoint: '/depot-products', keys: ['depot_id', 'product_id'], fields: [
        { name: 'depot_id', label: 'Нефтебаза', type: 'select', options: depotOpt },
        { name: 'product_id', label: 'Продукт', type: 'select', options: productOpt },
        { name: 'available_volume', label: 'Доступный объём, л', type: 'number' },
      ],
    },
    stations: {
      title: 'АЗС', endpoint: '/stations', fields: [
        { name: 'name', label: 'Название', type: 'text' },
        { name: 'address', label: 'Адрес', type: 'text' },
        { name: 'latitude', label: 'Широта', type: 'number' },
        { name: 'longitude', label: 'Долгота', type: 'number' },
        { name: 'service_minutes', label: 'Обслуживание, мин', type: 'number' },
      ],
    },
    tanks: {
      title: 'Резервуары', endpoint: '/tanks', fields: [
        { name: 'station_id', label: 'АЗС', type: 'select', options: stationOpt },
        { name: 'product_id', label: 'Продукт', type: 'select', options: productOpt },
        { name: 'number', label: 'Номер', type: 'number' },
        { name: 'capacity', label: 'Вместимость, л', type: 'number' },
        { name: 'current_volume', label: 'Остаток, л', type: 'number' },
        { name: 'available_volume', label: 'Доступно, л', type: 'number' },
        { name: 'measured_at', label: 'Время замера', type: 'datetime' },
      ],
    },
    trucks: {
      title: 'Бензовозы и их параметры', endpoint: '/trucks', fields: [
        { name: 'reg_number', label: 'Госномер', type: 'text' },
        { name: 'available', label: 'Доступен', type: 'bool' },
        { name: 'curb_mass', label: 'Снаряжённая масса, кг', type: 'number' },
        { name: 'max_gross_mass', label: 'Допустимая полная масса, кг', type: 'number' },
        { name: 'has_pump', label: 'Насос', type: 'bool' },
        { name: 'has_meter', label: 'Измерительная система', type: 'bool' },
      ],
    },
    compartments: {
      title: 'Отсеки', endpoint: '/compartments', fields: [
        { name: 'truck_id', label: 'Бензовоз', type: 'select', options: truckOpt },
        { name: 'number', label: 'Номер', type: 'number' },
        { name: 'capacity', label: 'Вместимость, л', type: 'number' },
      ],
    },
    compProducts: {
      title: 'Разрешённые продукты отсеков', endpoint: '/compartment-products', keys: ['compartment_id', 'product_id'], fields: [
        { name: 'compartment_id', label: 'Отсек', type: 'select', options: compOpt },
        { name: 'product_id', label: 'Продукт', type: 'select', options: productOpt },
      ],
    },
    fillRules: {
      title: 'Допустимые заполнения отсеков', endpoint: '/fill-rules', fields: [
        { name: 'compartment_id', label: 'Отсек', type: 'select', options: compOpt },
        {
          name: 'purpose', label: 'Назначение', type: 'select',
          options: [{ value: 'loading', label: 'при загрузке' }, { value: 'transit', label: 'в пути' }],
        },
        { name: 'min_volume', label: 'От, л', type: 'number' },
        { name: 'max_volume', label: 'До, л', type: 'number' },
      ],
    },
    axles: {
      title: 'Группы осей', endpoint: '/axle-groups', fields: [
        { name: 'truck_id', label: 'Бензовоз', type: 'select', options: truckOpt },
        { name: 'name', label: 'Название', type: 'text' },
        { name: 'empty_load', label: 'Нагрузка без груза, кг', type: 'number' },
        { name: 'max_load', label: 'Допустимая нагрузка, кг', type: 'number' },
      ],
    },
    axleLoads: {
      title: 'Доли нагрузки отсеков на оси', endpoint: '/axle-loads', keys: ['compartment_id', 'axle_group_id'], fields: [
        { name: 'compartment_id', label: 'Отсек', type: 'select', options: compOpt },
        { name: 'axle_group_id', label: 'Группа осей', type: 'select', options: axleOpt },
        { name: 'load_share', label: 'Доля нагрузки (0–1)', type: 'number' },
      ],
    },
  };

  const current = tabs[tab];

  return (
    <>
      <h1>Справочники</h1>
      <div className="tabs">
        {Object.entries(tabs).map(([k, x]) => (
          <button key={k} className={k === tab ? '' : 'secondary'} onClick={() => setTab(k)}>{x.title}</button>
        ))}
      </div>
      <CrudTable key={tab} title={current.title} endpoint={current.endpoint} keys={current.keys}
                 fields={current.fields} onChange={refresh} />
    </>
  );
}
